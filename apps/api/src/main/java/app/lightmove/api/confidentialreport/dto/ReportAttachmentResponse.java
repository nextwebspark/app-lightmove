package app.lightmove.api.confidentialreport.dto;

import java.util.UUID;

/**
 * A document a created report's PDF carries: the version pinned at Create and its file name then. {@code onFile} is
 * false once that version is deleted, and the PDF leaves it out.
 */
public record ReportAttachmentResponse(UUID documentId, UUID versionId, String fileName, boolean onFile) {}
