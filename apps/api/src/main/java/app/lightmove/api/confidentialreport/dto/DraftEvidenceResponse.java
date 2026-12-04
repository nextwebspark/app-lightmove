package app.lightmove.api.confidentialreport.dto;

import app.lightmove.api.confidentialreport.model.DraftEvidence;

public record DraftEvidenceResponse(String from, String quote) {

    static DraftEvidenceResponse of(DraftEvidence evidence) {
        return new DraftEvidenceResponse(evidence.from(), evidence.quote());
    }
}
