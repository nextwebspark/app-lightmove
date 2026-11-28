package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.Size;

/** An employer, school or course as the review panel leaves it: its heading and its lines. */
public record DraftEntryEdit(
        @Size(max = ReportDraftLimits.LONGEST_TITLE, message = "Keep it under 200 characters") String title,
        @Size(max = ReportDraftLimits.LONGEST_VALUE, message = "Keep it under 4,000 characters") String text
) {}
