package app.lightmove.api.candidate.model;

import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** A position mapped an executive, by any door: published inside the adding transaction. */
@NamedInterface(name = "api", propagate = false)
public record CandidateAdded(UUID workspaceId, UUID projectId, UUID candidateId, UUID personId, UUID addedBy) {}
