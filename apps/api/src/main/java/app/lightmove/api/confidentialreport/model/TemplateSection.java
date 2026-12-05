package app.lightmove.api.confidentialreport.model;

/** One of an uploaded template's own sections, by its heading and the paragraph it starts at. */
public record TemplateSection(String title, String from) {}
