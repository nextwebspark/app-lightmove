package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A template read again from {@code version}; {@code hint} says what the last reading got wrong. */
public record TemplateReadAgainRequest(@NotNull Long version, @Size(max = 500) String hint) {}
