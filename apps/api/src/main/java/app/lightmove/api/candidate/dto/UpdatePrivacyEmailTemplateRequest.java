package app.lightmove.api.candidate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The firm's words for one privacy email: a subject and a body of paragraphs split by blank lines (#1477). */
public record UpdatePrivacyEmailTemplateRequest(@NotBlank @Size(max = 200) String subject,
                                                @NotBlank @Size(max = 4000) String body) {}
