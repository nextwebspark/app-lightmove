package app.lightmove.api.confidentialreport.dto;

import app.lightmove.api.confidentialreport.model.DraftWrittenPart;
import java.util.List;

/** A part a firm's own template asks for: its tag, its label, the role it is written for, and what it says. */
public record DraftWrittenPartResponse(String tag, String label, Integer role, String value, String source,
                                       List<DraftEvidenceResponse> evidence) {

    static DraftWrittenPartResponse of(DraftWrittenPart part) {
        return new DraftWrittenPartResponse(part.tag(), part.label(), part.role(), part.value(), part.source().value(),
                part.evidence().stream().map(DraftEvidenceResponse::of).toList());
    }
}
