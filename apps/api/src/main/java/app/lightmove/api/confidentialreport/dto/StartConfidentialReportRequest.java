package app.lightmove.api.confidentialreport.dto;

import java.util.UUID;

/** Start a draft: the template ({@code standard}, the default) and the CV to read, or none. */
public record StartConfidentialReportRequest(String template, UUID cvVersionId) {}
