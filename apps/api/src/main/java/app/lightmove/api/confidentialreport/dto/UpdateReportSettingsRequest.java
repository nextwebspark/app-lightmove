package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** The colours and credit line of Standard; the print logo has its own route. {@code #} and case are optional. */
public record UpdateReportSettingsRequest(
        @NotNull @Pattern(regexp = "#?[0-9A-Fa-f]{6}", message = "Enter a colour as six hex digits, like #0F5C63")
        String accentColour,
        boolean showCreditLine
) {}
