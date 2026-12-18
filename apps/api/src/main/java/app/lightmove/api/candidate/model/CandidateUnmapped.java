package app.lightmove.api.candidate.model;

import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** An executive taken off a mandate, published in the removing transaction before their row goes. */
@NamedInterface(name = "api", propagate = false)
public record CandidateUnmapped(UUID workspaceId, UUID projectId, UUID candidateId, UUID personId,
                                UUID removedBy) {}
