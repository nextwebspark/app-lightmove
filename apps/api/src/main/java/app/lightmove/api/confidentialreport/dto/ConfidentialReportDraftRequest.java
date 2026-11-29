package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * The draft as the review panel leaves it, against the {@code version} it was read at. Fields it leaves out keep their
 * value; career, education and training are replaced whole.
 */
public record ConfidentialReportDraftRequest(
        @NotNull Long version,
        @Valid @Size(max = ReportDraftLimits.MOST_FIELDS) List<DraftFieldEdit> fields,
        @Valid @Size(max = ReportDraftLimits.MOST_ENTRIES) List<DraftEntryEdit> career,
        @Valid @Size(max = ReportDraftLimits.MOST_ENTRIES) List<DraftEntryEdit> education,
        @Valid @Size(max = ReportDraftLimits.MOST_ENTRIES) List<DraftEntryEdit> training
) {}
