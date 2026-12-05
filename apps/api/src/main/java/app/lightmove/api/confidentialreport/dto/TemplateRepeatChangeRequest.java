package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotNull;

/** An admin's word on a repeated block: kept as read, and whether the template's further examples stay in it. */
public record TemplateRepeatChangeRequest(@NotNull Long version, @NotNull Boolean keepExamples) {}
