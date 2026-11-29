package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** The layout each report keeps where the template offers several, against the {@code version} the page read. */
public record TemplateChoiceChangeRequest(@NotNull Long version, @NotNull @Min(0) Integer keep) {}
