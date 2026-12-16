package app.lightmove.api.confidentialreport.dto;

import java.util.UUID;

/** The template new reports start in: an uploaded one that is published, or null for Standard. */
public record DefaultTemplateRequest(UUID templateId) {}
