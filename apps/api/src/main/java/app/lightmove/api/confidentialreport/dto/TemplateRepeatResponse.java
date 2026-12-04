package app.lightmove.api.confidentialreport.dto;

/**
 * A block repeated once per item of {@code field}: table rows, or paragraphs. {@code examples} counts the template's
 * further example blocks after it, which no report shows unless {@code keepExamples}; {@code filled} is false where no
 * part inside it is filled yet.
 */
public record TemplateRepeatResponse(String id, String field, String fieldLabel, boolean rows, int examples,
                                     boolean keepExamples, boolean filled, boolean flagged, boolean confirmed) {}
