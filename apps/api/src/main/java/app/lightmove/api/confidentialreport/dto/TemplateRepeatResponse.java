package app.lightmove.api.confidentialreport.dto;

/** A block repeated once per item of {@code field}, and whether it waits for an admin to confirm it. */
public record TemplateRepeatResponse(String id, String field, String fieldLabel, boolean rows, boolean flagged) {}
