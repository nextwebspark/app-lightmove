package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * What fills one part, against the {@code version} the page read: its kind, its field (a catalogue key, or
 * {@code custom} with a label and an instruction), and what an empty value does.
 */
public record TemplatePartChangeRequest(
        @NotNull Long version,
        @NotNull String kind,
        String field,
        @Size(max = 80) String label,
        @Size(max = 500) String instruction,
        @NotNull String ifEmpty
) {}
