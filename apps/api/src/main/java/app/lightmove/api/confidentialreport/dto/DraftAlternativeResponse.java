package app.lightmove.api.confidentialreport.dto;

import app.lightmove.api.confidentialreport.model.DraftAlternative;

public record DraftAlternativeResponse(String source, String from, String value, String quote) {

    static DraftAlternativeResponse of(DraftAlternative alternative) {
        return new DraftAlternativeResponse(alternative.source().value(), alternative.from(), alternative.value(),
                alternative.quote());
    }
}
