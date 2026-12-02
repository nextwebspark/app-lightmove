package app.lightmove.api.confidentialreport.dto;

/**
 * Text left as the template has it that reads like its example ({@code reason}: a placeholder, or a contact), in the
 * template's {@code section}; {@code decision} is null until an admin keeps or removes it.
 */
public record TemplateLeftoverResponse(String paragraph, String section, String text, String reason,
                                       String decision) {}
