package app.lightmove.api.confidentialreport.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** What a drafted value rests on: where ("CV", "Call · 14 Sep 2026, 12:40") and the words there. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DraftEvidence(String from, String quote) {

    public static final String FROM_CV = "CV";

    public static DraftEvidence fromCv(String snippet) {
        return new DraftEvidence(FROM_CV, snippet);
    }
}
