package app.lightmove.api.candidate.dto;

import jakarta.validation.constraints.Size;
import java.util.UUID;

/** What proves an answer recorded by hand (#1474): one of the person's documents, or their words, never both. */
public record ConsentEvidenceRequest(UUID documentId, @Size(max = 4000) String text) {}
