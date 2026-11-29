package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.AiRunScope;
import app.lightmove.api.candidate.constant.PersonActivityKind;
import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.candidate.constant.ScorecardStatus;
import app.lightmove.api.candidate.dto.AssessmentAiDecisionResponse;
import app.lightmove.api.candidate.dto.CandidateScorecardResponse;
import app.lightmove.api.candidate.dto.ConfirmAiDraftRequest;
import app.lightmove.api.candidate.dto.CriterionScoreRequest;
import app.lightmove.api.candidate.dto.SaveScorecardRequest;
import app.lightmove.api.candidate.model.AiDraftDecision;
import app.lightmove.api.candidate.model.AiScorecardDraft;
import app.lightmove.api.candidate.model.Candidate;
import app.lightmove.api.candidate.model.CandidateAssessmentAiDecision;
import app.lightmove.api.candidate.model.CandidateScorecard;
import app.lightmove.api.candidate.model.CriterionScore;
import app.lightmove.api.candidate.model.ProjectScorecards;
import app.lightmove.api.candidate.model.RankedPerson;
import app.lightmove.api.candidate.model.ScorecardCriterion;
import app.lightmove.api.candidate.model.ScorecardStanding;
import app.lightmove.api.candidate.model.ScorecardTally;
import app.lightmove.api.candidate.model.ScoringBrief;
import app.lightmove.api.candidate.repository.CandidateRepository;
import app.lightmove.api.candidate.repository.CandidateScorecardRepository;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.common.constant.CompetencyPanel;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.core.stream.ProjectStreamKind;
import app.lightmove.api.core.stream.ProjectStreamPublisher;
import app.lightmove.api.position.model.BriefCompetencies;
import app.lightmove.api.position.service.PositionService;
import app.lightmove.api.project.repository.ProjectRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * A consultant's assessment of an executive against the position's brief — the drawer's Assessment tab. Read
 * against the brief as it stands, since the competencies can change after a score was given: a renamed or
 * removed one keeps its score as retired, a new one arrives unscored. Staff-only, behind WORK_EXECUTE.
 */
@Service
@RequiredArgsConstructor
public class CandidateScorecardService {

    private final ProjectRepository projects;
    private final CandidateRepository candidates;
    private final CandidateScorecardRepository scorecards;
    private final PersonEmployerResolver employers;
    private final PositionService positions;
    private final UserRepository users;
    private final EvidenceSourceNaming sourceNames;
    private final PersonActivityRecorder activity;
    private final AuditService audit;
    private final ProjectStreamPublisher stream;
    private final AssessmentAiDecisions aiDecisions;

    @Transactional(readOnly = true)
    public CandidateScorecardResponse read(UUID workspaceId, UUID projectId, UUID candidateId) {
        projects.requireInWorkspace(projectId, workspaceId);
        Candidate candidate = candidates.requireInProject(candidateId, projectId);
        CandidateScorecard scorecard = scorecards.findByCandidateIdAndWorkspaceId(candidate.getId(), workspaceId)
                .orElse(null);
        return respond(workspaceId, scorecard, briefOf(workspaceId, projectId));
    }

    /**
     * Every assessment of the position tallied against its brief, best first and cut at {@code cap}: the Ranking
     * chapter's read. An AI draft nobody has confirmed is tallied as unscored, so it never shapes the order (#1469); one
     * left holding no score against a competency the brief has today ranks nobody, and is counted as unassessed.
     */
    @Transactional(readOnly = true)
    public ProjectScorecards rankingInputsOf(UUID workspaceId, UUID projectId, int cap) {
        projects.requireInWorkspace(projectId, workspaceId);
        ScoringBrief brief = briefOf(workspaceId, projectId);
        record Tallied(CandidateScorecard scorecard, ScorecardTally tally) {}
        List<Tallied> assessed = scorecards.findByProjectIdAndWorkspaceId(projectId, workspaceId).stream()
                .map(scorecard -> new Tallied(scorecard, ScorecardScoring.tally(brief.criteria(),
                        brief.technicalShare(), scorecard.scoresOutsideAiDraft())))
                .filter(tallied -> tallied.tally().scoredCount() > 0)
                .sorted(Comparator.comparingInt((Tallied tallied) -> tallied.tally().overall()).reversed()
                        .thenComparing(tallied -> tallied.scorecard().getCandidateId()))
                .toList();
        List<Tallied> kept = assessed.stream().limit(cap).toList();

        List<UUID> keptIds = kept.stream().map(tallied -> tallied.scorecard().getCandidateId()).toList();
        Map<UUID, Candidate> rowOf = keptIds.isEmpty() ? Map.of()
                : candidates.findByProjectIdAndIdIn(projectId, keptIds).stream()
                        .collect(Collectors.toMap(Candidate::getId, Function.identity()));
        List<Tallied> mapped = kept.stream()
                .filter(tallied -> rowOf.containsKey(tallied.scorecard().getCandidateId()))
                .toList();
        List<Candidate> rows = mapped.stream().map(tallied -> rowOf.get(tallied.scorecard().getCandidateId())).toList();
        Map<UUID, String> logoOf = rows.isEmpty() ? Map.of() : employers.logosOfMappings(workspaceId, rows);
        Map<UUID, String> nameOf = namesOf(mapped.stream()
                .map(tallied -> tallied.scorecard().getReviewedBy())
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));

        List<ScorecardStanding> standings = mapped.stream()
                .map(tallied -> {
                    CandidateScorecard scorecard = tallied.scorecard();
                    Candidate row = rowOf.get(scorecard.getCandidateId());
                    return new ScorecardStanding(RankedPerson.of(row, logoOf.get(row.getId())),
                            scorecard.getStatus(), scorecard.getUpdatedAt(), scorecard.getReviewedAt(),
                            scorecard.getReviewedBy() == null ? null : nameOf.get(scorecard.getReviewedBy()),
                            tallied.tally(), unconfirmedOf(scorecard, brief));
                })
                .toList();
        return new ProjectScorecards(brief.criteria(), brief.technicalShare(), standings, assessed.size(),
                candidates.countByProjectId(projectId));
    }

    private static int unconfirmedOf(CandidateScorecard scorecard, ScoringBrief brief) {
        return (int) brief.criteria().stream()
                .map(ScorecardCriterion::matchKey)
                .distinct()
                .filter(scorecard.getAiDrafted()::contains)
                .count();
    }

    @Transactional
    public CandidateScorecardResponse save(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                                           SaveScorecardRequest request, HttpServletRequest httpRequest) {
        projects.requireInWorkspace(projectId, workspaceId);
        Candidate candidate = candidates.requireInProject(candidateId, projectId);
        CandidateScorecard scorecard = scorecards.findByCandidateIdAndWorkspaceId(candidate.getId(), workspaceId)
                .orElse(null);
        Long heldVersion = scorecard == null ? null : scorecard.getVersion();
        if (!Objects.equals(heldVersion, request.version())) {
            throw ApiException.of(ErrorCode.CANDIDATE_ASSESSMENT_STALE);
        }
        ScoringBrief brief = briefOf(workspaceId, projectId);
        boolean wasReviewed = scorecard != null && scorecard.getStatus() == ScorecardStatus.REVIEWED;
        if (scorecard == null) {
            scorecard = CandidateScorecard.startFor(candidate, workspaceId);
        }
        List<CriterionScore> held = scorecard.getScores();
        Instant now = Instant.now();
        List<AiDraftDecision> decided = scorecard.record(merged(held, request.scores(), brief.criteria()),
                request.report().toReport(), request.markReviewed(), userId, now);
        CandidateScorecard saved = saveOrRefuseStale(scorecard);
        aiDecisions.record(saved, decided, userId, now);

        if (request.markReviewed()) {
            activity.record(candidate, userId, PersonActivityKind.ASSESSMENT_REVIEWED);
        }
        ScorecardTally tally = ScorecardScoring.tally(brief.criteria(), brief.technicalShare(), saved.getScores());
        audit.projectEvent(request.markReviewed() ? ProjectEventType.CANDIDATE_ASSESSMENT_REVIEWED
                        : ProjectEventType.CANDIDATE_ASSESSMENT_SAVED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidate.getId().toString())
                .detail("scoredCount", String.valueOf(tally.scoredCount()))
                .detail("wasReviewed", String.valueOf(wasReviewed))
                .record();
        return respond(workspaceId, saved, brief);
    }

    /**
     * The AI's draft written over everything no consultant holds a judgement on, against the brief as it stands now:
     * a criterion the brief dropped while the model read is let go, and each score takes today's weight.
     * {@code REQUIRES_NEW} so the write commits on its own, after the model call and outside any transaction held
     * across it; a racing save fails it, and the caller asks again over the fresh row.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public CandidateScorecardResponse applyAiDraft(UUID workspaceId, UUID projectId, UUID candidateId,
                                                   UUID requestedBy, AiScorecardDraft draft) {
        projects.requireInWorkspace(projectId, workspaceId);
        Candidate candidate = candidates.requireInProject(candidateId, projectId);
        ScoringBrief brief = briefOf(workspaceId, projectId);
        CandidateScorecard scorecard = scorecards.findByCandidateIdAndWorkspaceId(candidate.getId(), workspaceId)
                .orElseGet(() -> CandidateScorecard.startFor(candidate, workspaceId));
        scorecard.applyAiDraft(alignedToBrief(draft.scores(), brief.criteria()), draft.report(), draft.answeredBy(),
                Instant.now());
        CandidateScorecard saved = scorecards.saveAndFlush(scorecard);
        activity.record(candidate, requestedBy, PersonActivityKind.AI_ASSESSED,
                PersonActivityDetails.of("scope", AiRunScope.ASSESSMENT));
        stream.publish(projectId, ProjectStreamKind.CANDIDATE_ENRICHED);
        return respond(workspaceId, saved, brief);
    }

    /** Confirm: one AI draft adopted as it stands, and its decision logged in the same transaction. */
    @Transactional
    public CandidateScorecardResponse confirm(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                                              ConfirmAiDraftRequest request, HttpServletRequest httpRequest) {
        projects.requireInWorkspace(projectId, workspaceId);
        Candidate candidate = candidates.requireInProject(candidateId, projectId);
        CandidateScorecard scorecard = scorecards.findByCandidateIdAndWorkspaceId(candidate.getId(), workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.ASSESSMENT_DRAFT_ALREADY_DECIDED));
        if (!Objects.equals(scorecard.getVersion(), request.version())) {
            throw ApiException.of(ErrorCode.CANDIDATE_ASSESSMENT_STALE);
        }
        AiDraftDecision kept = scorecard.confirm(request.key(), userId);
        CandidateScorecard saved = saveOrRefuseStale(scorecard);
        aiDecisions.record(saved, List.of(kept), userId, Instant.now());
        audit.projectEvent(ProjectEventType.CANDIDATE_ASSESSMENT_SAVED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidate.getId().toString())
                .detail("confirmed", "1")
                .record();
        return respond(workspaceId, saved, briefOf(workspaceId, projectId));
    }

    /** The assessment's AI decisions log, newest first, each colleague named as they stand today. */
    @Transactional(readOnly = true)
    public List<AssessmentAiDecisionResponse> aiDecisionsOf(UUID workspaceId, UUID projectId, UUID candidateId) {
        projects.requireInWorkspace(projectId, workspaceId);
        Candidate candidate = candidates.requireInProject(candidateId, projectId);
        CandidateScorecard scorecard = scorecards.findByCandidateIdAndWorkspaceId(candidate.getId(), workspaceId)
                .orElse(null);
        if (scorecard == null) {
            return List.of();
        }
        List<CandidateAssessmentAiDecision> rows = aiDecisions.of(scorecard);
        Map<UUID, String> nameOf = namesOf(rows.stream()
                .map(CandidateAssessmentAiDecision::getDecidedBy)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        Map<String, CriterionScore> spelledAs = criteriaByKey(briefOf(workspaceId, projectId), scorecard);
        return rows.stream().map(row -> lineOf(row, spelledAs, nameOf)).toList();
    }

    /**
     * Whether a person decided on an AI draft on any assessment of the position — the report's AI-assisted line, read
     * by a client seat too. It answers that one fact and nothing of any assessment.
     */
    @Transactional(readOnly = true)
    public boolean isAiAssisted(UUID workspaceId, UUID projectId) {
        projects.requireInWorkspace(projectId, workspaceId);
        return aiDecisions.anyOnProject(workspaceId, projectId);
    }

    private static Map<String, CriterionScore> criteriaByKey(ScoringBrief brief, CandidateScorecard scorecard) {
        Map<String, CriterionScore> byKey = new LinkedHashMap<>();
        brief.criteria().forEach(criterion -> byKey.putIfAbsent(criterion.matchKey(),
                new CriterionScore(criterion.panel(), criterion.name(), criterion.weight(), null, null)));
        scorecard.getScores().forEach(score -> byKey.putIfAbsent(score.matchKey(), score));
        return byKey;
    }

    private static AssessmentAiDecisionResponse lineOf(CandidateAssessmentAiDecision row,
                                                       Map<String, CriterionScore> spelledAs,
                                                       Map<UUID, String> nameOf) {
        String key = row.getDraftKey();
        ScorecardReportSection section = Arrays.stream(ScorecardReportSection.values())
                .filter(each -> CandidateScorecard.draftKeyOf(each).equals(key))
                .findFirst()
                .orElse(null);
        CriterionScore criterion = section == null ? spelledAs.get(key) : null;
        String panel = section != null ? null : criterion != null ? criterion.panel().value() : panelOf(key);
        String name = section != null ? null
                : criterion != null ? criterion.name() : key.substring(key.indexOf(':') + 1);
        return new AssessmentAiDecisionResponse(key, panel, name, section == null ? null : section.value(),
                row.getOutcome().value(), row.getAiScore(), row.getFinalScore(), row.getDraftedAt(),
                row.getDecidedAt(), row.getDecidedBy() == null ? null : nameOf.get(row.getDecidedBy()));
    }

    private static String panelOf(String key) {
        int colon = key.indexOf(':');
        return colon < 0 ? null : Arrays.stream(CompetencyPanel.values())
                .filter(panel -> panel.name().equals(key.substring(0, colon)))
                .map(CompetencyPanel::value)
                .findFirst()
                .orElse(null);
    }

    /** Whether Assess with AI has anything left to draft — false once every score and section is a consultant's. */
    @Transactional(readOnly = true)
    public boolean hasOpenFor(UUID workspaceId, UUID projectId, UUID candidateId) {
        projects.requireInWorkspace(projectId, workspaceId);
        Candidate candidate = candidates.requireInProject(candidateId, projectId);
        List<String> criterionKeys = briefOf(workspaceId, projectId).criteria().stream()
                .map(ScorecardCriterion::matchKey)
                .toList();
        return scorecards.findByCandidateIdAndWorkspaceId(candidate.getId(), workspaceId)
                .map(scorecard -> scorecard.hasOpenAmong(criterionKeys))
                .orElse(true);
    }

    static List<CriterionScore> alignedToBrief(List<CriterionScore> drafted, List<ScorecardCriterion> brief) {
        Map<String, ScorecardCriterion> briefByKey = new LinkedHashMap<>();
        brief.forEach(criterion -> briefByKey.putIfAbsent(criterion.matchKey(), criterion));
        Map<String, CriterionScore> aligned = new LinkedHashMap<>();
        for (CriterionScore score : drafted) {
            ScorecardCriterion criterion = briefByKey.get(score.matchKey());
            if (criterion != null) {
                aligned.putIfAbsent(criterion.matchKey(), score.against(criterion));
            }
        }
        return new ArrayList<>(aligned.values());
    }

    /**
     * A teammate's save landing between this one's read and its write is the same refusal as a stale version, never
     * a generic conflict: the first-save race is the unique constraint's (mapped where every constraint is), an update
     * race {@code @Version}'s.
     */
    private CandidateScorecard saveOrRefuseStale(CandidateScorecard scorecard) {
        try {
            return scorecards.saveAndFlush(scorecard);
        } catch (ObjectOptimisticLockingFailureException raced) {
            throw ApiException.of(ErrorCode.CANDIDATE_ASSESSMENT_STALE);
        }
    }

    /**
     * What a save leaves on file: every score sent against a criterion the brief has today, under the brief's own
     * spelling and weight, and every score already held against a criterion it no longer has — the editor never
     * sends those, and dropping them would lose a consultant's judgement to a teammate's rename. A score sent for a
     * criterion the brief dropped while the tab was open is let go.
     */
    static List<CriterionScore> merged(List<CriterionScore> held, List<CriterionScoreRequest> sent,
                                       List<ScorecardCriterion> brief) {
        Map<String, ScorecardCriterion> briefByKey = new LinkedHashMap<>();
        brief.forEach(criterion -> briefByKey.putIfAbsent(criterion.matchKey(), criterion));
        Map<String, CriterionScore> kept = new LinkedHashMap<>();
        for (CriterionScoreRequest score : sent) {
            CompetencyPanel panel = ApiValueEnum.require(CompetencyPanel.class, score.panel(), "competency panel");
            ScorecardCriterion criterion = briefByKey.get(CriterionScore.keyOf(panel, score.name()));
            if (criterion == null) {
                continue;
            }
            String evidence = score.evidence() == null || score.evidence().isBlank() ? null : score.evidence();
            CriterionScore stored = new CriterionScore(criterion.panel(), criterion.name(), criterion.weight(),
                    score.score(), evidence);
            if (!stored.holdsNothing()) {
                kept.putIfAbsent(stored.matchKey(), stored);
            }
        }
        for (CriterionScore score : held) {
            if (!briefByKey.containsKey(score.matchKey())) {
                kept.putIfAbsent(score.matchKey(), score);
            }
        }
        return new ArrayList<>(kept.values());
    }

    /** The brief's competencies as an assessment is scored against them: what a ranking scenario reweighs. */
    @Transactional(readOnly = true)
    public ScoringBrief scoringBriefOf(UUID workspaceId, UUID projectId) {
        projects.requireInWorkspace(projectId, workspaceId);
        return briefOf(workspaceId, projectId);
    }

    private ScoringBrief briefOf(UUID workspaceId, UUID projectId) {
        BriefCompetencies brief = positions.competenciesOf(workspaceId, projectId);
        List<ScorecardCriterion> criteria = brief.competencies().stream()
                .map(competency -> new ScorecardCriterion(competency.panel(), competency.name(),
                        competency.description(), competency.weight()))
                .toList();
        return new ScoringBrief(criteria, brief.technicalShare());
    }

    private CandidateScorecardResponse respond(UUID workspaceId, CandidateScorecard scorecard, ScoringBrief brief) {
        List<CriterionScore> held = scorecard == null ? List.of() : scorecard.getScores();
        ScorecardTally tally = ScorecardScoring.tally(brief.criteria(), brief.technicalShare(), held);
        return CandidateScorecardResponse.of(scorecard, tally,
                scorecard == null ? null : nameOf(scorecard.getUpdatedBy()),
                scorecard == null ? null : nameOf(scorecard.getReviewedBy()),
                sourceNames.namesOf(workspaceId, scorecard));
    }

    private Map<UUID, String> namesOf(Set<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return users.findAllById(userIds).stream()
                .filter(user -> user.getFullName() != null)
                .collect(Collectors.toMap(User::getId, User::getFullName));
    }

    private String nameOf(UUID userId) {
        return userId == null ? null : namesOf(Set.of(userId)).get(userId);
    }
}
