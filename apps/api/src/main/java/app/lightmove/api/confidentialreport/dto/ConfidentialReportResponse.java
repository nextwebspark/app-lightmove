package app.lightmove.api.confidentialreport.dto;

import app.lightmove.api.confidentialreport.model.CandidateConfidentialReport;
import java.time.Instant;
import java.util.UUID;

/**
 * A candidate's confidential report for one position: {@code status} {@code none} until one is started, the draft once
 * there is one, and the person document it was created as.
 */
public record ConfidentialReportResponse(String status, String failure, String template, UUID cvVersionId,
                                         Long version, ConfidentialReportDraftResponse draft, UUID documentId,
                                         Instant updatedAt) {

    public static final String NONE = "none";

    public static ConfidentialReportResponse none() {
        return new ConfidentialReportResponse(NONE, null, null, null, null, null, null, null);
    }

    public static ConfidentialReportResponse of(CandidateConfidentialReport report) {
        return new ConfidentialReportResponse(report.getStatus().value(),
                report.getFailure() == null ? null : report.getFailure().value(), report.getTemplate().value(),
                report.getCvVersionId(), report.getVersion(),
                report.getDraft() == null ? null : ConfidentialReportDraftResponse.of(report.getDraft()),
                report.getPersonDocumentId(), report.getUpdatedAt());
    }
}
