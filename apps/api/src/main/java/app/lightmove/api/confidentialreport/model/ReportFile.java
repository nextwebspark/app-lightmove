package app.lightmove.api.confidentialreport.model;

/** A file a report route answers with: the name to save it under, and its bytes. */
public record ReportFile(String fileName, byte[] content) {}
