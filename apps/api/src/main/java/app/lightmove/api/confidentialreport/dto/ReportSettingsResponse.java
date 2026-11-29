package app.lightmove.api.confidentialreport.dto;

import java.time.Instant;
import java.util.List;

/**
 * Standard's branding. {@code printLogo} is null where reports use the workspace logo, or the firm's name where the
 * workspace has none ({@code workspaceLogo}); {@code pdfPreview} says whether a preview can be a PDF here, or only
 * Word. {@code defaultAttachments} are the document categories a new draft ticks. {@code updatedAt} is null until an
 * admin first saves.
 */
public record ReportSettingsResponse(String accentColour, String defaultAccentColour, boolean showCreditLine,
                                     ReportPrintLogoResponse printLogo, boolean workspaceLogo, boolean pdfPreview,
                                     List<String> defaultAttachments, Instant updatedAt) {}
