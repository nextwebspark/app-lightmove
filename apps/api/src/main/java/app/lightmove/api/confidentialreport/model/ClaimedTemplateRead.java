package app.lightmove.api.confidentialreport.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A template file the worker has claimed to read: whose, which, the admin's hint, and the token its writes carry. */
public record ClaimedTemplateRead(UUID versionId, UUID workspaceId, UUID templateId, String originalStorageKey,
                                  @Nullable String hint, UUID token) {}
