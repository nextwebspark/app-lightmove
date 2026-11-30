package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * The draft as the review panel leaves it, against the {@code version} it was read at. Fields it leaves out keep their
 * value; career, education, training and the attached documents, in order, are replaced whole. A written part left
 * out keeps what it says.
 */
public record ConfidentialReportDraftRequest(
        @NotNull Long version,
        @Valid @Size(max = ReportDraftLimits.MOST_FIELDS) List<DraftFieldEdit> fields,
        @Valid @Size(max = ReportDraftLimits.MOST_ENTRIES) List<DraftEntryEdit> career,
        @Valid @Size(max = ReportDraftLimits.MOST_ENTRIES) List<DraftEntryEdit> education,
        @Valid @Size(max = ReportDraftLimits.MOST_ENTRIES) List<DraftEntryEdit> training,
        @Size(max = ReportDraftLimits.MOST_ATTACHMENTS) List<UUID> attachments,
        @Valid @Size(max = ReportDraftLimits.MOST_WRITTEN_PARTS) List<DraftWrittenPartEdit> written
) {

    public ConfidentialReportDraftRequest(Long version, List<DraftFieldEdit> fields, List<DraftEntryEdit> career,
                                          List<DraftEntryEdit> education, List<DraftEntryEdit> training,
                                          List<UUID> attachments) {
        this(version, fields, career, education, training, attachments, null);
    }
}
