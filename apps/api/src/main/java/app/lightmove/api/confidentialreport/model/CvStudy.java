package app.lightmove.api.confidentialreport.model;

/** A school and its qualification, or a course and a line of detail, with its dates, as the CV words them. */
public record CvStudy(String name, String detail, String dates, String snippet) {}
