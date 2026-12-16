package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * One value as the review panel leaves it: {@code picked} the alternative chosen where the sources disagree, otherwise
 * {@code value} as written. A value left as the draft had it keeps its source.
 */
public record DraftFieldEdit(
        @NotBlank String key,
        @Size(max = ReportDraftLimits.LONGEST_VALUE, message = "Keep it under 4,000 characters") String value,
        @PositiveOrZero Integer picked
) {}
