package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;

/** An employer, school or course as the review panel leaves it: its heading, its lines and its written parts. */
public record DraftEntryEdit(
        @Size(max = ReportDraftLimits.LONGEST_TITLE, message = "Keep it under 200 characters") String title,
        @Size(max = ReportDraftLimits.LONGEST_VALUE, message = "Keep it under 4,000 characters") String text,
        @Valid @Size(max = ReportDraftLimits.MOST_WRITTEN_PARTS) List<DraftWrittenPartEdit> written
) {

    public DraftEntryEdit(String title, String text) {
        this(title, text, null);
    }
}
