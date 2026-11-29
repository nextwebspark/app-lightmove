package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A step on a template read at {@code version}; {@code hint}, for a read again, says what the last one got wrong. */
public record TemplateVersionRequest(@NotNull Long version, @Size(max = 500) String hint) {}
