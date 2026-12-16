package app.lightmove.api.confidentialreport.dto;

import java.util.List;

/** A place offering two or more layouts: each option's title and the one each report keeps. */
public record TemplateChoiceResponse(String id, List<String> options, int keep, boolean flagged, boolean confirmed) {}
