package app.lightmove.api.confidentialreport.model;

/** One line of the candidate's details, its label already worded: Current role, Location, Notice period… */
public record ReportFact(String label, String value) {}
