package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** A written part as the review panel leaves it, found by its tag and, inside an employer, its role. */
public record DraftWrittenPartEdit(
        @NotBlank String tag,
        @PositiveOrZero Integer role,
        @Size(max = ReportDraftLimits.LONGEST_VALUE, message = "Keep it under 4,000 characters") String value
) {}
