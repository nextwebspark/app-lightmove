package app.lightmove.api.confidentialreport.model;

/**
 * How the Standard template looks for one workspace: the firm's name and logo, the accent colour of its headings, rules
 * and rating bars ({@code #RRGGBB}), and whether its last page says "Prepared with Uncava".
 */
public record ReportBranding(String firmName, ReportLogo logo, String accentColour, boolean creditLine) {}
