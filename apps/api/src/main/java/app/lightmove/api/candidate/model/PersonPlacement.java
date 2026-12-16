package app.lightmove.api.candidate.model;

import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** Where a person is mapped: their candidate row on one position. */
@NamedInterface(name = "api", propagate = false)
public record PersonPlacement(UUID personId, UUID projectId, UUID candidateId) {}
