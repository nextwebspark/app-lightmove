package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportFailure;
import app.lightmove.api.confidentialreport.constant.ReportStatus;
import app.lightmove.api.confidentialreport.constant.ReportTemplateKind;
import app.lightmove.api.core.persistence.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/** The latest confidential report on one person for one position (V272); the worker claims it in SQL. */
@Entity
@Table(name = "app_lm_confidential_report")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CandidateConfidentialReport extends BaseEntity {

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "person_id", nullable = false, updatable = false)
    private UUID personId;

    @Column(name = "candidate_id", nullable = false, updatable = false)
    private UUID candidateId;

    @Enumerated(EnumType.STRING)
    @Column(name = "template", nullable = false, length = 16)
    private ReportTemplateKind template;

    @Column(name = "cv_version_id")
    private @Nullable UUID cvVersionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ReportStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "failure", length = 32)
    private @Nullable ReportFailure failure;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "draft", columnDefinition = "jsonb")
    private @Nullable ReportDraft draft;

    @Column(name = "person_document_id")
    private @Nullable UUID personDocumentId;

    @Column(name = "requested_by")
    private @Nullable UUID requestedBy;

    /** The worker's claim; set and cleared by {@code ConfidentialReportClaims}, read here to fence its writes. */
    @Column(name = "claim_token")
    private @Nullable UUID claimToken;

    @Column(name = "claims", nullable = false)
    private int claims;

    /** Whether AI was on when the draft was asked for: the budget was spent then, so the worker never asks past it. */
    @Column(name = "ai_allowed", nullable = false)
    private boolean aiAllowed;

    /** Whether the model was ever asked to read the CV; kept past the draft, whose document outlives a new one. */
    @Column(name = "ai_read_cv", nullable = false)
    private boolean aiReadCv;

    @Column(name = "ai_wrote_evaluation", nullable = false)
    private boolean aiWroteEvaluation;

    @Column(name = "ai_wrote_template_parts", nullable = false)
    private boolean aiWroteTemplateParts;

    @Column(name = "template_version_id")
    private @Nullable UUID templateVersionId;

    /** What the filed document's PDF carries: pinned at Create, kept through a new draft until the next Create. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "attachments", nullable = false, columnDefinition = "jsonb")
    private List<ReportAttachment> attachments = List.of();

    @Column(name = "draft_changed_at", nullable = false)
    private Instant draftChangedAt;

    public static CandidateConfidentialReport queued(UUID workspaceId, UUID projectId, UUID personId,
                                                     UUID candidateId, ReportTemplateChoice template,
                                                     @Nullable UUID cvVersionId, UUID requestedBy,
                                                     boolean aiAllowed) {
        CandidateConfidentialReport report = new CandidateConfidentialReport();
        report.workspaceId = workspaceId;
        report.projectId = projectId;
        report.personId = personId;
        report.candidateId = candidateId;
        report.queueAgain(template, cvVersionId, requestedBy, aiAllowed);
        return report;
    }

    /** A new draft from the sources as they are now; a report already filed stays the document re-creating adds to. */
    public void queueAgain(ReportTemplateChoice template, @Nullable UUID cvVersionId, UUID requestedBy,
                           boolean aiAllowed) {
        this.template = template.kind();
        this.templateVersionId = template.versionId();
        this.cvVersionId = cvVersionId;
        this.requestedBy = requestedBy;
        this.aiAllowed = aiAllowed;
        this.status = ReportStatus.QUEUED;
        this.failure = null;
        this.draft = null;
        this.claimToken = null;
        this.claims = 0;
    }

    /** Every write the application makes is the draft's change; a reference a deletion clears is not. */
    @PrePersist
    @PreUpdate
    void draftChanged() {
        this.draftChangedAt = Instant.now();
    }

    public boolean isClaimedBy(UUID token) {
        return status == ReportStatus.RUNNING && token.equals(claimToken);
    }

    public void drafted(ReportDraft drafted) {
        this.draft = drafted;
        this.status = ReportStatus.REVIEW;
        this.claimToken = null;
    }

    /** What the model was asked, whatever it answered and whether or not the draft was then written. */
    public void modelAsked(boolean readCv, boolean wroteEvaluation, boolean wroteTemplateParts) {
        this.aiReadCv |= readCv;
        this.aiWroteEvaluation |= wroteEvaluation;
        this.aiWroteTemplateParts |= wroteTemplateParts;
    }

    /** The template its draft is written for, as pinned when it was started. */
    public ReportTemplateChoice templateChoice() {
        return new ReportTemplateChoice(template, templateVersionId);
    }

    public void failed(ReportFailure why) {
        this.status = ReportStatus.FAILED;
        this.failure = why;
        this.claimToken = null;
    }

    /** A draft the review panel can show: drafted, or kept beside a created report for Edit and re-create. */
    public boolean isReviewable() {
        return (status == ReportStatus.REVIEW || status == ReportStatus.CREATED) && draft != null;
    }

    public boolean isInProgress() {
        return status == ReportStatus.QUEUED || status == ReportStatus.RUNNING;
    }

    /** Created at least once, so a document is on file that the next Create adds a version to. */
    public boolean wasCreated() {
        return status == ReportStatus.CREATED || personDocumentId != null;
    }

    public void keep(ReportDraft edited) {
        this.draft = edited;
    }

    /** The draft stays, for Edit and re-create. */
    public void created(ReportDraft settled, UUID documentId, List<ReportAttachment> carried) {
        this.draft = settled;
        this.personDocumentId = documentId;
        this.attachments = List.copyOf(carried);
        this.status = ReportStatus.CREATED;
        this.failure = null;
        this.claimToken = null;
    }

    /**
     * A Create a new draft overtook: the new draft stays, and the next Create adds to this document. The version just
     * filed is the document's latest, so its attachments are the ones its PDF carries.
     */
    public void filedAs(UUID documentId, List<ReportAttachment> carried) {
        if (personDocumentId == null) {
            this.personDocumentId = documentId;
        }
        this.attachments = List.copyOf(carried);
    }
}
