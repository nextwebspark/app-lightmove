package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.AiDraftAvailability;
import app.lightmove.api.candidate.constant.AiRunScope;
import app.lightmove.api.candidate.constant.PersonActivityKind;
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
import app.lightmove.api.candidate.model.ScorecardReport;
import app.lightmove.api.candidate.model.ScorecardStanding;
import app.lightmove.api.candidate.model.ScorecardTally;
import app.lightmove.api.candidate.model.ScoringBrief;
import app.lightmove.api.candidate.repository.CandidateRepository;
import app.lightmove.api.candidate.repository.CandidateScorecardRepository;
import app.lightmove.api.common.constant.CompetencyPanel;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.constant.ApiValueEnum;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.core.stream.ProjectStreamKind;
import app.lightmove.api.core.stream.ProjectStreamPublisher;
import app.lightmove.api.position.model.BriefCompetencies;
import app.lightmove.api.position.service.PositionService;
import app.lightmove.api.project.service.ProjectLookup;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.ArrayList;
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
import org.springframework.modulith.NamedInterface;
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
@NamedInterface(name = "api", propagate = false)
public class CandidateScorecardService {

    private final ProjectLookup projects;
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
    private final CandidateMaterialService material;

    @Transactional(readOnly = true)
    public CandidateScorecardResponse read(UUID workspaceId, UUID projectId, UUID candidateId) {
        projects.requireInWorkspace(projectId, workspaceId);
        Candidate candidate = candidates.requireInProject(candidateId, projectId);
        CandidateScorecard scorecard = scorecards.findByCandidateIdAndWorkspaceId(candidate.getId(), workspaceId)
                .orElse(null);
        return respond(workspaceId, projectId, candidateId, scorecard, briefOf(workspaceId, projectId));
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

    /**
     * A draft, or a submit: the AI drafts it names in {@code keep} adopted as they stand, any it changed or emptied
     * decided as such, all in one write. A reviewed assessment submitted again unchanged is answered as it is, with no
     * second review on the timeline or in the audit.
     */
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
        List<CriterionScore> sentScores = merged(scorecard.getScores(), request.scores(), brief.criteria());
        ScorecardReport sentReport = request.report().toReport();
        if (wasReviewed && request.markReviewed() && request.keptDrafts().isEmpty()
                && scorecard.holdsAlready(sentScores, sentReport)) {
            return respond(workspaceId, projectId, candidateId, scorecard, brief);
        }
        Instant now = Instant.now();
        List<AiDraftDecision> decided = scorecard.record(sentScores, sentReport, request.keptDrafts(),
                request.markReviewed(), userId, now);
        CandidateScorecard saved = saveOrRefuseStale(scorecard);
        aiDecisions.record(saved, decided, userId, now);
        stream.publish(projectId, ProjectStreamKind.CANDIDATE_ENRICHED);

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
        return respond(workspaceId, projectId, candidateId, saved, brief);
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
        return respond(workspaceId, projectId, candidateId, saved, brief);
    }

    /**
     * Confirm: one AI draft adopted as it stands, and its decision logged in the same transaction. Announced, as a save
     * is, so a colleague's open drawer rereads it before their next confirm rather than meeting a stale refusal.
     */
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
        stream.publish(projectId, ProjectStreamKind.CANDIDATE_ENRICHED);
        audit.projectEvent(ProjectEventType.CANDIDATE_ASSESSMENT_SAVED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidate.getId().toString())
                .detail("confirmed", "1")
                .record();
        return respond(workspaceId, projectId, candidateId, saved, briefOf(workspaceId, projectId));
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
        Map<String, CriterionScore> spelledAs = AssessmentAiDecisionResponse.spellingsOf(
                briefOf(workspaceId, projectId).criteria(), scorecard.getScores());
        return rows.stream().map(row -> AssessmentAiDecisionResponse.of(row, spelledAs, nameOf)).toList();
    }

    /**
     * Whether a person decided on an AI draft on any assessment of the position — the report's AI-assisted line, read
     * by a client seat too. It answers that one fact and nothing of any assessment; the caller has scoped the position.
     */
    @Transactional(readOnly = true)
    public boolean isAiAssisted(UUID workspaceId, UUID projectId) {
        return aiDecisions.anyOnProject(workspaceId, projectId);
    }

    /** Whether Assess with AI would draft anything, as its button reads it and its endpoint is refused by it. */
    @Transactional(readOnly = true)
    public AiDraftAvailability aiDraftAvailabilityOf(UUID workspaceId, UUID projectId, UUID candidateId) {
        projects.requireInWorkspace(projectId, workspaceId);
        Candidate candidate = candidates.requireInProject(candidateId, projectId);
        CandidateScorecard scorecard = scorecards.findByCandidateIdAndWorkspaceId(candidate.getId(), workspaceId)
                .orElse(null);
        return availabilityOf(projectId, candidateId, scorecard, briefOf(workspaceId, projectId));
    }

    /**
     * Open while something is left to draft; once the AI has read the executive, only again when a note, a document or
     * a call's transcript has been filed since — a second read of the same material would draft the same.
     */
    private AiDraftAvailability availabilityOf(UUID projectId, UUID candidateId, CandidateScorecard scorecard,
                                               ScoringBrief brief) {
        if (scorecard == null) {
            return AiDraftAvailability.OPEN;
        }
        List<String> criterionKeys = brief.criteria().stream().map(ScorecardCriterion::matchKey).toList();
        if (!scorecard.hasOpenAmong(criterionKeys)) {
            return AiDraftAvailability.NOTHING_LEFT;
        }
        Instant lastRead = scorecard.getAiDraftedAt();
        if (lastRead == null) {
            return AiDraftAvailability.OPEN;
        }
        return material.lastFiledAt(projectId, candidateId).filter(filed -> filed.isAfter(lastRead)).isPresent()
                ? AiDraftAvailability.OPEN
                : AiDraftAvailability.NOTHING_NEW;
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

    private CandidateScorecardResponse respond(UUID workspaceId, UUID projectId, UUID candidateId,
                                               CandidateScorecard scorecard, ScoringBrief brief) {
        List<CriterionScore> held = scorecard == null ? List.of() : scorecard.getScores();
        ScorecardTally tally = ScorecardScoring.tally(brief.criteria(), brief.technicalShare(), held);
        return CandidateScorecardResponse.of(scorecard, tally,
                scorecard == null ? null : nameOf(scorecard.getUpdatedBy()),
                scorecard == null ? null : nameOf(scorecard.getReviewedBy()),
                sourceNames.namesOf(workspaceId, scorecard),
                availabilityOf(projectId, candidateId, scorecard, brief));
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
