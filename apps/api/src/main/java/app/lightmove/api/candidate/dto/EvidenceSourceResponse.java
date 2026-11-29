package app.lightmove.api.candidate.dto;

import app.lightmove.api.candidate.model.EvidenceSource;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One chip of a drafted score's or section's Sources line: what it is, what it says, and when. */
public record EvidenceSourceResponse(String kind, UUID refId, String label, Instant at) {

    static List<EvidenceSourceResponse> listOf(List<EvidenceSource> sources) {
        return sources.stream()
                .map(source -> new EvidenceSourceResponse(source.kind().value(), source.refId(), source.label(),
                        source.at()))
                .toList();
    }
}
