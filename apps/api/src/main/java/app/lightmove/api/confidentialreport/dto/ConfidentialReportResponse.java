package app.lightmove.api.confidentialreport.dto;

import app.lightmove.api.confidentialreport.model.CandidateConfidentialReport;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A candidate's confidential report for one position: {@code status} {@code none} until one is started, the draft once
 * there is one, the person document it was created as and what that document's PDF carries after its last page.
 * {@code expiresAt} is when a draft in review, or a failed one, expires unless it is changed first; null otherwise.
 */
public record ConfidentialReportResponse(String status, String failure, String template, UUID cvVersionId,
                                         Long version, ConfidentialReportDraftResponse draft, UUID documentId,
                                         List<ReportAttachmentResponse> attachments, Instant updatedAt,
                                         Instant expiresAt) {

    public static final String NONE = "none";

    public static ConfidentialReportResponse none() {
        return new ConfidentialReportResponse(NONE, null, null, null, null, null, null, List.of(), null, null);
    }

    /** {@code onFile} are the pinned versions not deleted since. */
    public static ConfidentialReportResponse of(CandidateConfidentialReport report, Set<UUID> onFile,
                                                Instant expiresAt) {
        return new ConfidentialReportResponse(report.getStatus().value(),
                report.getFailure() == null ? null : report.getFailure().value(), report.getTemplate().value(),
                report.getCvVersionId(), report.getVersion(),
                report.getDraft() == null ? null : ConfidentialReportDraftResponse.of(report.getDraft()),
                report.getPersonDocumentId(),
                report.getAttachments().stream()
                        .map(attachment -> new ReportAttachmentResponse(attachment.documentId(),
                                attachment.versionId(), attachment.fileName(),
                                onFile.contains(attachment.versionId())))
                        .toList(),
                report.getUpdatedAt(), expiresAt);
    }
}
