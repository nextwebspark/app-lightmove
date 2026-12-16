package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Keep or remove each of the template's leftover {@code paragraphs}, against the {@code version} the page read. */
public record TemplateLeftoversChangeRequest(@NotNull Long version,
                                             @NotEmpty @Size(max = 500) List<@NotBlank String> paragraphs,
                                             @NotBlank String decision) {}
