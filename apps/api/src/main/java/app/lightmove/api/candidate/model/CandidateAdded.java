package app.lightmove.api.candidate.model;

import java.util.UUID;

/** A position mapped an executive, by any door: published inside the adding transaction. */
public record CandidateAdded(UUID workspaceId, UUID projectId, UUID candidateId, UUID personId, UUID addedBy) {}
