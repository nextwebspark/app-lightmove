package app.lightmove.api.confidentialreport.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;

/**
 * One of the person's documents a created report's PDF carries: the version it was created with, and the file name it
 * had then, which still names it once the document is deleted.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReportAttachment(UUID documentId, UUID versionId, String fileName) {}
