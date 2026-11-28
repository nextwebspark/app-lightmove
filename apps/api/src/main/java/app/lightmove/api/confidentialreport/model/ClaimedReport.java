package app.lightmove.api.confidentialreport.model;

import java.util.UUID;

/** A report the worker has claimed: whose and where, which CV, who asked, and the token its writes carry. */
public record ClaimedReport(UUID id, UUID workspaceId, UUID projectId, UUID personId, UUID candidateId,
                            UUID cvVersionId, UUID requestedBy, UUID token) {}
