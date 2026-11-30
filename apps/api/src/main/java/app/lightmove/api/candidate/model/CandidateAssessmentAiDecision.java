package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.AiDraftOutcome;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * What the AI drafted on one score or report section of an assessment against what a person kept (V265): the AI
 * decisions log, staff-only like the assessment. Written once, in the transaction that adopted the value.
 * {@code @Immutable} for {@code PersonActivity}'s reason: a JSON column read back can look dirty and flush an update.
 */
@Entity
@Table(name = "app_lm_candidate_assessment_ai_decision")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CandidateAssessmentAiDecision {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @Column(name = "scorecard_id", nullable = false, updatable = false)
    private UUID scorecardId;

    @Column(name = "candidate_id", nullable = false, updatable = false)
    private UUID candidateId;

    @Column(name = "draft_key", nullable = false, updatable = false)
    private String draftKey;

    @Column(name = "prompt_id", updatable = false)
    private String promptId;

    @Column(name = "prompt_version", updatable = false)
    private Integer promptVersion;

    @Column(name = "ai_score", updatable = false)
    private Integer aiScore;

    @Column(name = "ai_text", updatable = false)
    private String aiText;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_sources", nullable = false, updatable = false)
    private List<EvidenceSource> aiSources = new ArrayList<>();

    @Column(name = "drafted_at", updatable = false)
    private Instant draftedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 16, updatable = false)
    private AiDraftOutcome outcome;

    @Column(name = "final_score", updatable = false)
    private Integer finalScore;

    @Column(name = "final_text", updatable = false)
    private String finalText;

    @Column(name = "decided_by", updatable = false)
    private UUID decidedBy;

    @Column(name = "decided_at", nullable = false, updatable = false)
    private Instant decidedAt;

    public static CandidateAssessmentAiDecision of(CandidateScorecard scorecard, AiDraftDecision decision,
                                                   UUID decidedBy, Instant decidedAt) {
        CandidateAssessmentAiDecision row = new CandidateAssessmentAiDecision();
        row.workspaceId = scorecard.getWorkspaceId();
        row.scorecardId = scorecard.getId();
        row.candidateId = scorecard.getCandidateId();
        row.draftKey = decision.key();
        AiDraftOrigin origin = decision.origin();
        row.promptId = origin == null ? null : origin.promptId();
        row.promptVersion = origin == null ? null : origin.promptVersion();
        row.draftedAt = origin == null ? null : origin.draftedAt();
        row.aiScore = decision.aiScore();
        row.aiText = decision.aiText();
        row.aiSources = new ArrayList<>(decision.aiSources());
        row.outcome = decision.outcome();
        row.finalScore = decision.finalScore();
        row.finalText = decision.finalText();
        row.decidedBy = decidedBy;
        row.decidedAt = decidedAt;
        return row;
    }
}
