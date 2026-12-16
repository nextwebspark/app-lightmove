package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.DraftFieldKey;

/** One line of the candidate's details: Current role, Location, Notice period… Its label is worded where it is drawn. */
public record ReportFact(DraftFieldKey field, String value) {}
