package app.lightmove.api.confidentialreport.dto;

import java.util.List;

/** One of the template's own sections, with the parts, repeats and layout choices that start in it. */
public record TemplateSectionResponse(String title, List<TemplatePartResponse> parts,
                                      List<TemplateRepeatResponse> repeats, List<TemplateChoiceResponse> choices) {}
