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

    private static final String REPORT_KEY_PREFIX = "report:";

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
        return REPORT_KEY_PREFIX + section.value();
    }

    /**
     * Writes what was sent over what was held, and answers a decision for each AI draft the save took from the AI: a
     * value changed or cleared is the consultant's from then on, and a criterion the AI could not score that a person
     * scored is theirs too. Marking it reviewed stamps who and when, and is refused while any AI draft is still
     * unconfirmed (#1469): a draft is adopted one at a time, never wholesale by a submit. Any other save is a draft
     * again. What a value was drafted from, and that one could not be drafted, are never the sender's to say: a value
     * kept as it was keeps its sources, a changed one loses them, and an insufficient-evidence mark stays until
     * somebody scores or writes there.
     */
    public List<AiDraftDecision> record(List<CriterionScore> newScores, ScorecardReport newReport,
                                        boolean markReviewed, UUID by, Instant at) {
        Set<String> stillDrafted = stillDrafted(newScores, newReport);
        if (markReviewed && !stillDrafted.isEmpty()) {
            throw ApiException.of(ErrorCode.ASSESSMENT_UNCONFIRMED_SCORES);
        }
        List<CriterionScore> keptScores = withHeldEvidence(newScores);
        ScorecardReport keptReport = withHeldEvidence(newReport);
        List<AiDraftDecision> decided = decisionsOn(keptScores, keptReport, stillDrafted);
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

    /**
     * Confirm on the Assessment tab: one AI draft adopted as it stands, keeping what it rests on. Refused when the key
     * holds no AI draft — a teammate confirmed, changed or cleared it first, or it never was one.
     */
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

    /**
     * One section rewritten by a researcher outside the tab — words applied from a call, which the researcher chose and
     * could edit in Suggest changes. The section is theirs from then on, so an AI draft it still held is answered as
     * changed; like any save it makes the assessment a draft again.
     */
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

    /**
     * Whether a draft could still write anything: a criterion or section nobody holds or cleared, one still the AI's, or
     * one the AI found too little evidence for, which a note or a call filed since may now speak to.
     */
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
        for (ScorecardReportSection section : ScorecardReportSection.values()) {
            if (draftKeyOf(section).equals(key)) {
                String text = report.textOf(section);
                return new AiDraftDecision(key, AiDraftOutcome.KEPT, null, text,
                        report.evidenceOf(section).sources(), originOf(key), null, text);
            }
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

    private static Map<String, CriterionScore> byKey(List<CriterionScore> scores) {
        Map<String, CriterionScore> byKey = new LinkedHashMap<>();
        scores.forEach(score -> byKey.putIfAbsent(score.matchKey(), score));
        return byKey;
    }
}
