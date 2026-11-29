package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotNull;

/** A step on a template read at {@code version}. */
public record TemplateVersionRequest(@NotNull Long version) {}
