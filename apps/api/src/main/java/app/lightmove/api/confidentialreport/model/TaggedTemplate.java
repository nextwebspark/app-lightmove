package app.lightmove.api.confidentialreport.model;

/** What reading a template found, and the tagged copy written from it. */
public record TaggedTemplate(TemplateMapping mapping, byte[] tagged) {}
