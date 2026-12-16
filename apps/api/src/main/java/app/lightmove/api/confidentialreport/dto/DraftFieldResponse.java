package app.lightmove.api.confidentialreport.dto;

import app.lightmove.api.confidentialreport.model.DraftField;
import java.util.List;

/** One value and its source chip; {@code settled} false while the sources disagree and nobody has picked. */
public record DraftFieldResponse(String key, String value, String source, String from,
                                 List<DraftEvidenceResponse> evidence, List<DraftAlternativeResponse> alternatives,
                                 boolean settled) {

    static DraftFieldResponse of(DraftField field) {
        return new DraftFieldResponse(field.key().value(), field.value(), field.source().value(), field.from(),
                field.evidence().stream().map(DraftEvidenceResponse::of).toList(),
                field.alternatives().stream().map(DraftAlternativeResponse::of).toList(), field.settled());
    }
}
