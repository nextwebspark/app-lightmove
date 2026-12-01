package app.lightmove.api.candidate.model;

import java.util.UUID;

/**
 * An executive's status on a position changed, by any door: published inside the changing transaction. Carries the
 * status keys and label alone; a reason's note is a person's words and never rides here.
 */
public record CandidateStatusChanged(UUID workspaceId, UUID projectId, UUID candidateId, UUID personId,
                                     String fromStatus, String toStatus, String toLabel, boolean outOfProcess,
                                     UUID changedBy) {}
