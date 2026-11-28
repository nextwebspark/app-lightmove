package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportFailure;
import app.lightmove.api.confidentialreport.constant.ReportStatus;
import app.lightmove.api.confidentialreport.constant.ReportTemplateKind;
import app.lightmove.api.core.persistence.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/**
 * The latest confidential report on one person for one position (V258): its draft and job state, and once created the
 * person document it was filed as. The worker's claim columns are taken by {@code ConfidentialReportClaims}; a new
 * draft starts their count again.
 */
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

    public static CandidateConfidentialReport queued(UUID workspaceId, UUID projectId, UUID personId,
                                                     UUID candidateId, ReportTemplateKind template,
                                                     @Nullable UUID cvVersionId, UUID requestedBy) {
        CandidateConfidentialReport report = new CandidateConfidentialReport();
        report.workspaceId = workspaceId;
        report.projectId = projectId;
        report.personId = personId;
        report.candidateId = candidateId;
        report.queueAgain(template, cvVersionId, requestedBy);
        return report;
    }

    /** A new draft from the sources as they are now; a report already filed stays the document re-creating adds to. */
    public void queueAgain(ReportTemplateKind template, @Nullable UUID cvVersionId, UUID requestedBy) {
        this.template = template;
        this.cvVersionId = cvVersionId;
        this.requestedBy = requestedBy;
        this.status = ReportStatus.QUEUED;
        this.failure = null;
        this.draft = null;
        this.claimToken = null;
        this.claims = 0;
    }

    /** Whether {@code token} still holds the job: a claim taken again after a stall fences out the old one. */
    public boolean isClaimedBy(UUID token) {
        return status == ReportStatus.RUNNING && token.equals(claimToken);
    }

    public void drafted(ReportDraft drafted) {
        this.draft = drafted;
        this.status = ReportStatus.REVIEW;
        this.claimToken = null;
    }

    public void failed(ReportFailure why) {
        this.status = ReportStatus.FAILED;
        this.failure = why;
        this.claimToken = null;
    }

    public boolean isInProgress() {
        return status == ReportStatus.QUEUED || status == ReportStatus.RUNNING;
    }

    /** The researcher's settled values, kept between Keep as draft and Create. */
    public void keep(ReportDraft edited) {
        this.draft = edited;
    }

    /** Filed as {@code documentId}; the draft stays, for Edit and re-create. */
    public void created(ReportDraft settled, UUID documentId) {
        this.draft = settled;
        this.personDocumentId = documentId;
        this.status = ReportStatus.CREATED;
        this.failure = null;
    }
}
