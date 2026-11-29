package app.lightmove.api.confidentialreport.model;

import java.util.UUID;

/** A template file the worker has claimed to read: whose, which, the admin's hint, and the token its writes carry. */
public record ClaimedTemplateRead(UUID versionId, UUID workspaceId, UUID templateId, String originalStorageKey,
                                  String hint, UUID requestedBy, UUID token) {}
