package app.lightmove.api.confidentialreport.model;

/** Who prepared the report and how the client reaches them; each but the name may be missing. */
public record ReportConsultant(String name, String title, String email, String phone) {}
