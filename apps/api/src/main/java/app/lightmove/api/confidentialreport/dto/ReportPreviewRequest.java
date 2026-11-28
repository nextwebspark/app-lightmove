package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Branding not yet saved, to preview Standard in: the page's own accent and credit line, with the logo as kept. */
public record ReportPreviewRequest(
        @NotNull @Pattern(regexp = "#?[0-9A-Fa-f]{6}", message = "Enter a colour as six hex digits, like #0F5C63")
        String accentColour,
        boolean showCreditLine
) {}
