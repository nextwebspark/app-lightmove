package app.lightmove.api.confidentialreport.model;

/**
 * The appointment a report is written for. {@code clientLabel} is the workspace's word for who it is for — Business unit
 * or Client — and {@code clientName} that business unit or client, if the position names one.
 */
public record ReportPosition(String title, String clientLabel, String clientName) {}
