package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * The colours, the credit line and the categories a new draft attaches; the print logo has its own route. {@code #} and
 * case are optional; {@code defaultAttachments} left out keeps those saved.
 */
public record UpdateReportSettingsRequest(
        @NotNull @Pattern(regexp = "#?[0-9A-Fa-f]{6}", message = "Enter a colour as six hex digits, like #0F5C63")
        String accentColour,
        boolean showCreditLine,
        @Size(max = 6) List<String> defaultAttachments
) {}
