package app.lightmove.api.confidentialreport.dto;

import java.util.UUID;

/**
 * Start a draft: in one of the workspace's own published templates ({@code templateId}), in Standard ({@code template}
 * {@code standard}), or, naming neither, in the workspace's default; and the CV to read, or none.
 */
public record StartConfidentialReportRequest(String template, UUID templateId, UUID cvVersionId) {}
