package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.AiDraftOutcome;
import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.candidate.constant.ScorecardStatus;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.llm.model.PromptVersionRef;
import app.lightmove.api.core.persistence.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A consultant's assessment of one mapped executive against the position's brief (V135): a score per competency
 * and a written report, either of which the AI may have drafted (V136). Staff-only — it ranks a person — so it
 * never rides {@code CandidateResponse}, which a client seat reads.
 */
@Entity
@Table(name = "app_lm_candidate_scorecard")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CandidateScorecard extends BaseEntity {

    /** The unique constraint two first saves of one assessment race on. */
    public static final String ONE_PER_MAPPING = "app_lm_candidate_scorecard_candidate_uk";

    public static final int MIN_SCORE = 0;
    public static final int MAX_SCORE = 10;
    public static final int MAX_EVIDENCE = 2000;
    public static final int MAX_REPORT_SECTION = 4000;

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "candidate_id", nullable = false, updatable = false)
    private UUID candidateId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ScorecardStatus status = ScorecardStatus.DRAFT;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "scores", nullable = false)
    private List<CriterionScore> scores = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "report", nullable = false)
    private ScorecardReport report = ScorecardReport.empty();

    /** The criteria and report sections still holding the AI's draft untouched: {@link #draftKeyOf} keys. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_drafted", nullable = false)
    private Set<String> aiDrafted = new HashSet<>();

    /** Which prompt version drafted each value in {@link #aiDrafted}, and when (V265); one drafted before has none. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_draft_origins", nullable = false)
    private Map<String, AiDraftOrigin> aiDraftOrigins = new HashMap<>();

    /** Keys whose AI draft a person cleared (V265): no later draft writes there again, though a person still may. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_declined", nullable = false)
    private Set<String> aiDeclined = new HashSet<>();

    @Column(name = "ai_drafted_at")
    private Instant aiDraftedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    public static CandidateScorecard startFor(Candidate candidate, UUID workspaceId) {
        CandidateScorecard scorecard = new CandidateScorecard();
        scorecard.workspaceId = workspaceId;
        scorecard.projectId = candidate.getProjectId();
        scorecard.candidateId = candidate.getId();
        return scorecard;
    }

    /** Every score but an AI draft nobody has confirmed yet: what a ranking may count (#1469). */
    public List<CriterionScore> scoresOutsideAiDraft() {
        return scores.stream().filter(score -> !aiDrafted.contains(score.matchKey())).toList();
    }

    public static String draftKeyOf(ScorecardReportSection section) {
        return section.draftKey();
    }

    public List<AiDraftDecision> record(List<CriterionScore> newScores, ScorecardReport newReport,
                                        boolean markReviewed, UUID by, Instant at) {
        return record(newScores, newReport, List.of(), markReviewed, by, at);
    }

    /**
     * Answers a decision for each AI draft the save took from the AI: one named in {@code keep} and sent as it stands
     * is kept, as Confirm keeps it; one sent changed or empty is changed or cleared. A submit is refused while any
     * draft is left (#1469): a draft is adopted only by name, never wholesale. Sources and insufficient-evidence marks
     * are never the sender's to say.
     */
    public List<AiDraftDecision> record(List<CriterionScore> newScores, ScorecardReport newReport,
                                        Collection<String> keep, boolean markReviewed, UUID by, Instant at) {
        if (!aiDrafted.containsAll(keep)) {
            throw ApiException.of(ErrorCode.ASSESSMENT_DRAFT_ALREADY_DECIDED);
        }
        Set<String> untouched = stillDrafted(newScores, newReport);
        Set<String> kept = new LinkedHashSet<>(keep);
        kept.retainAll(untouched);
        Set<String> stillDrafted = new HashSet<>(untouched);
        stillDrafted.removeAll(kept);
        if (markReviewed && !stillDrafted.isEmpty()) {
            throw ApiException.of(ErrorCode.ASSESSMENT_UNCONFIRMED_SCORES);
        }
        List<AiDraftDecision> decided = new ArrayList<>(kept.stream()
                .map(this::keptDecisionOf)
                .filter(Objects::nonNull)
                .toList());
        List<CriterionScore> keptScores = withHeldEvidence(newScores);
        ScorecardReport keptReport = withHeldEvidence(newReport);
        decided.addAll(decisionsOn(keptScores, keptReport, untouched));
        this.aiDeclined = declinedAfter(decided);
        this.aiDrafted = stillDrafted;
        this.aiDraftOrigins = originsOf(stillDrafted);
        this.scores = keptScores;
        this.report = keptReport;
        this.updatedBy = by;
        if (markReviewed) {
            this.status = ScorecardStatus.REVIEWED;
            this.reviewedBy = by;
            this.reviewedAt = at;
        } else {
            reopen();
        }
        return decided;
    }

    /** Whether a save would leave every judgement and section as it is, as a reviewed one submitted again does. */
    public boolean holdsAlready(List<CriterionScore> newScores, ScorecardReport newReport) {
        Map<String, CriterionScore> held = judgementsOf(scores);
        Map<String, CriterionScore> sent = judgementsOf(newScores);
        return held.keySet().equals(sent.keySet())
                && held.entrySet().stream()
                        .allMatch(entry -> entry.getValue().sameJudgementAs(sent.get(entry.getKey())))
                && Arrays.stream(ScorecardReportSection.values())
                        .allMatch(section -> Objects.equals(report.textOf(section), newReport.textOf(section)));
    }

    /** One AI draft adopted as it stands, with its sources; refused once a teammate has decided on it. */
    public AiDraftDecision confirm(String key, UUID by) {
        AiDraftDecision kept = aiDrafted.contains(key) ? keptDecisionOf(key) : null;
        if (kept == null) {
            throw ApiException.of(ErrorCode.ASSESSMENT_DRAFT_ALREADY_DECIDED);
        }
        Set<String> remaining = new HashSet<>(aiDrafted);
        remaining.remove(key);
        this.aiDrafted = remaining;
        this.aiDraftOrigins = originsOf(remaining);
        this.updatedBy = by;
        return kept;
    }

    /**
     * Writes the AI's draft wherever no person holds a judgement — never over a value confirmed, changed, scored or
     * cleared. Answers whether anything on file changed; a change makes it a draft again.
     */
    public boolean applyAiDraft(List<CriterionScore> draftedScores, ScorecardReport draftedReport,
                                PromptVersionRef answeredBy, Instant at) {
        Set<String> drafted = new HashSet<>(aiDrafted);
        Map<String, AiDraftOrigin> origins = new HashMap<>(aiDraftOrigins);
        AiDraftOrigin origin = AiDraftOrigin.of(answeredBy, at);
        boolean scoresChanged = takeDraftedScores(draftedScores, drafted, origins, origin);
        boolean reportChanged = takeDraftedReport(draftedReport, drafted, origins, origin);
        boolean changed = scoresChanged || reportChanged;
        this.aiDrafted = drafted;
        this.aiDraftOrigins = origins;
        this.aiDraftedAt = at;
        if (changed) {
            reopen();
        }
        return changed;
    }

    /** Words applied from a call, which the researcher chose: an AI draft the section held is answered as changed. */
    public Optional<AiDraftDecision> writeSection(ScorecardReportSection section, String text, UUID by) {
        String key = draftKeyOf(section);
        Optional<AiDraftDecision> decided = aiDrafted.contains(key)
                ? Optional.of(new AiDraftDecision(key, AiDraftOutcome.CHANGED, null, report.textOf(section),
                        report.evidenceOf(section).sources(), originOf(key), null, text))
                : Optional.empty();
        Set<String> drafted = new HashSet<>(aiDrafted);
        drafted.remove(key);
        this.aiDrafted = drafted;
        this.aiDraftOrigins = originsOf(drafted);
        this.report = report.withText(section, text).withEvidence(ReportSectionEvidence.none(section));
        this.updatedBy = by;
        reopen();
        return decided;
    }

    /** Whether a draft could still write anything; an insufficient-evidence mark stays open for a note filed since. */
    public boolean hasOpenAmong(Collection<String> criterionKeys) {
        Map<String, CriterionScore> held = byKey(scores);
        boolean criterionOpen = criterionKeys.stream().filter(key -> !aiDeclined.contains(key))
                .anyMatch(key -> !held.containsKey(key) || aiDrafted.contains(key)
                        || held.get(key).insufficientEvidence());
        boolean sectionOpen = Arrays.stream(ScorecardReportSection.values())
                .filter(section -> !aiDeclined.contains(draftKeyOf(section)))
                .anyMatch(section -> report.textOf(section) == null || aiDrafted.contains(draftKeyOf(section)));
        return criterionOpen || sectionOpen;
    }

    private boolean takeDraftedScores(List<CriterionScore> draftedScores, Set<String> drafted,
                                      Map<String, AiDraftOrigin> origins, AiDraftOrigin origin) {
        Map<String, CriterionScore> merged = byKey(scores);
        boolean changed = false;
        for (CriterionScore proposed : draftedScores) {
            String key = proposed.matchKey();
            CriterionScore held = merged.get(key);
            boolean heldByPerson = held != null && !drafted.contains(key) && !held.insufficientEvidence();
            if (aiDeclined.contains(key) || heldByPerson || (proposed.holdsNothing() && !proposed.insufficientEvidence())) {
                continue;
            }
            boolean markFlipped = held != null && proposed.insufficientEvidence() != held.insufficientEvidence();
            changed |= !proposed.sameJudgementAs(held) || markFlipped;
            merged.put(key, proposed);
            // There is no AI value to confirm, so an insufficient-evidence mark is never the AI's draft.
            if (proposed.insufficientEvidence()) {
                drafted.remove(key);
                origins.remove(key);
            } else {
                drafted.add(key);
                origins.put(key, origin);
            }
        }
        this.scores = new ArrayList<>(merged.values());
        return changed;
    }

    private boolean takeDraftedReport(ScorecardReport draftedReport, Set<String> drafted,
                                      Map<String, AiDraftOrigin> origins, AiDraftOrigin origin) {
        ScorecardReport nextReport = report;
        boolean changed = false;
        for (ScorecardReportSection section : ScorecardReportSection.values()) {
            String proposed = draftedReport.textOf(section);
            ReportSectionEvidence proposedEvidence = draftedReport.evidenceOf(section);
            boolean lacking = proposedEvidence.insufficientEvidence();
            String held = report.textOf(section);
            String key = draftKeyOf(section);
            boolean heldByPerson = held != null && !drafted.contains(key);
            if (aiDeclined.contains(key) || heldByPerson || (proposed == null && !lacking)) {
                continue;
            }
            String written = lacking ? null : proposed;
            changed |= !Objects.equals(written, held) || lacking != report.evidenceOf(section).insufficientEvidence();
            nextReport = nextReport.withText(section, written).withEvidence(proposedEvidence);
            if (lacking) {
                drafted.remove(key);
                origins.remove(key);
            } else {
                drafted.add(key);
                origins.put(key, origin);
            }
        }
        this.report = nextReport;
        return changed;
    }

    private List<AiDraftDecision> decisionsOn(List<CriterionScore> keptScores, ScorecardReport keptReport,
                                              Set<String> stillDrafted) {
        Map<String, CriterionScore> kept = byKey(keptScores);
        List<AiDraftDecision> decided = new ArrayList<>();
        byKey(scores).forEach((key, was) -> {
            CriterionScore now = kept.get(key);
            if (aiDrafted.contains(key) && !stillDrafted.contains(key)) {
                boolean cleared = now == null || now.holdsNothing();
                decided.add(new AiDraftDecision(key, cleared ? AiDraftOutcome.CLEARED : AiDraftOutcome.CHANGED,
                        was.score(), was.evidence(), was.sources(), originOf(key),
                        cleared ? null : now.score(), cleared ? null : now.evidence()));
            } else if (was.insufficientEvidence() && now != null && !now.insufficientEvidence()
                    && now.score() != null) {
                decided.add(new AiDraftDecision(key, AiDraftOutcome.SCORED, null, null, List.of(), null,
                        now.score(), now.evidence()));
            }
        });
        for (ScorecardReportSection section : ScorecardReportSection.values()) {
            String key = draftKeyOf(section);
            if (aiDrafted.contains(key) && !stillDrafted.contains(key)) {
                String now = keptReport.textOf(section);
                boolean cleared = now == null || now.isBlank();
                decided.add(new AiDraftDecision(key, cleared ? AiDraftOutcome.CLEARED : AiDraftOutcome.CHANGED,
                        null, report.textOf(section), report.evidenceOf(section).sources(), originOf(key), null,
                        cleared ? null : now));
            }
        }
        return decided;
    }

    private AiDraftDecision keptDecisionOf(String key) {
        Optional<ScorecardReportSection> section = ScorecardReportSection.ofDraftKey(key);
        if (section.isPresent()) {
            String text = report.textOf(section.get());
            return new AiDraftDecision(key, AiDraftOutcome.KEPT, null, text,
                    report.evidenceOf(section.get()).sources(), originOf(key), null, text);
        }
        CriterionScore held = byKey(scores).get(key);
        return held == null ? null : new AiDraftDecision(key, AiDraftOutcome.KEPT, held.score(), held.evidence(),
                held.sources(), originOf(key), held.score(), held.evidence());
    }

    private Set<String> declinedAfter(List<AiDraftDecision> decided) {
        Set<String> declined = new HashSet<>(aiDeclined);
        decided.stream()
                .filter(decision -> decision.outcome() == AiDraftOutcome.CLEARED)
                .forEach(decision -> declined.add(decision.key()));
        return declined;
    }

    /** A value drafted before V265 has no origin of its own; the last draft run is the nearest it has. */
    private AiDraftOrigin originOf(String key) {
        AiDraftOrigin origin = aiDraftOrigins.get(key);
        return origin != null ? origin : new AiDraftOrigin(null, null, aiDraftedAt);
    }

    private Map<String, AiDraftOrigin> originsOf(Set<String> drafted) {
        Map<String, AiDraftOrigin> kept = new HashMap<>(aiDraftOrigins);
        kept.keySet().retainAll(drafted);
        return kept;
    }

    private void reopen() {
        this.status = ScorecardStatus.DRAFT;
        this.reviewedBy = null;
        this.reviewedAt = null;
    }

    private Set<String> stillDrafted(List<CriterionScore> newScores, ScorecardReport newReport) {
        Map<String, CriterionScore> held = byKey(scores);
        Map<String, CriterionScore> sent = byKey(newScores);
        Set<String> kept = new HashSet<>();
        for (CriterionScore score : held.values()) {
            String key = score.matchKey();
            if (aiDrafted.contains(key) && score.sameJudgementAs(sent.get(key))) {
                kept.add(key);
            }
        }
        for (ScorecardReportSection section : ScorecardReportSection.values()) {
            String key = draftKeyOf(section);
            if (aiDrafted.contains(key) && Objects.equals(report.textOf(section), newReport.textOf(section))) {
                kept.add(key);
            }
        }
        return kept;
    }

    private List<CriterionScore> withHeldEvidence(List<CriterionScore> newScores) {
        Map<String, CriterionScore> held = byKey(scores);
        Map<String, CriterionScore> kept = new LinkedHashMap<>();
        for (CriterionScore sent : newScores) {
            if (sent.insufficientEvidence()) {
                kept.putIfAbsent(sent.matchKey(), sent);
                continue;
            }
            CriterionScore was = held.get(sent.matchKey());
            boolean unchanged = was != null && !was.holdsNothing() && sent.sameJudgementAs(was);
            kept.putIfAbsent(sent.matchKey(), new CriterionScore(sent.panel(), sent.name(), sent.weight(),
                    sent.score(), sent.evidence(), unchanged ? was.sources() : List.of(), false));
        }
        held.values().stream()
                .filter(CriterionScore::insufficientEvidence)
                .forEach(mark -> kept.putIfAbsent(mark.matchKey(), mark));
        return new ArrayList<>(kept.values());
    }

    private ScorecardReport withHeldEvidence(ScorecardReport newReport) {
        ScorecardReport kept = new ScorecardReport(newReport.careerSummary(), newReport.coreValue(),
                newReport.concerns(), newReport.workingStyle(), newReport.motivation());
        for (ScorecardReportSection section : ScorecardReportSection.values()) {
            if (Objects.equals(report.textOf(section), newReport.textOf(section))) {
                kept = kept.withEvidence(report.evidenceOf(section));
            }
        }
        return kept;
    }

    private static Map<String, CriterionScore> judgementsOf(List<CriterionScore> scores) {
        Map<String, CriterionScore> judged = new LinkedHashMap<>();
        scores.stream()
                .filter(score -> !score.holdsNothing())
                .forEach(score -> judged.putIfAbsent(score.matchKey(), score));
        return judged;
    }

    private static Map<String, CriterionScore> byKey(List<CriterionScore> scores) {
        Map<String, CriterionScore> byKey = new LinkedHashMap<>();
        scores.forEach(score -> byKey.putIfAbsent(score.matchKey(), score));
        return byKey;
    }
}
