package app.lightmove.api.candidate.model;

import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * An executive's status on a position changed, by any door: published inside the changing transaction. Carries the
 * status keys and label alone; a reason's note is a person's words and never rides here.
 */
@NamedInterface(name = "api", propagate = false)
public record CandidateStatusChanged(UUID workspaceId, UUID projectId, UUID candidateId, UUID personId,
                                     String fromStatus, String toStatus, String toLabel, boolean outOfProcess,
                                     UUID changedBy) {}
