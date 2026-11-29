package app.lightmove.api.confidentialreport.dto;

/** A block repeated once per item of {@code field}: table rows, or paragraphs. */
public record TemplateRepeatResponse(String id, String field, String fieldLabel, boolean rows) {}
