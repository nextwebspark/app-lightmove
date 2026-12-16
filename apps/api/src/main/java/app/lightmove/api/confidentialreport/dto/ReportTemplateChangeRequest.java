package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** A template's name, language and the documents a report in it attaches by default; each left out is unchanged. */
public record ReportTemplateChangeRequest(
        @Size(min = 1, max = 120) String name,
        @Pattern(regexp = "[a-z]{2,3}", message = "Pick a language") String language,
        @Size(max = 6) List<String> defaultAttachments
) {}
