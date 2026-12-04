package app.lightmove.api.confidentialreport.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A report the worker has claimed: whose and where, which CV, who asked and whether AI was on then, the version of
 * the firm's own template it is written for (none for Standard), and the token its writes carry.
 */
public record ClaimedReport(UUID id, UUID workspaceId, UUID projectId, UUID personId, UUID candidateId,
                            UUID cvVersionId, UUID requestedBy, boolean aiAllowed,
                            @Nullable UUID templateVersionId, UUID token) {}
