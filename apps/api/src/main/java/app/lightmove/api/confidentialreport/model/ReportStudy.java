package app.lightmove.api.confidentialreport.model;

/** A degree, course or certificate: when, where or what, and a line of detail. */
public record ReportStudy(String when, String name, String detail) {}
