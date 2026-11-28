package app.lightmove.api.confidentialreport.dto;

import app.lightmove.api.confidentialreport.model.DraftEntry;
import java.util.List;

public record DraftEntryResponse(String title, String text, String source, List<DraftEvidenceResponse> evidence) {

    static DraftEntryResponse of(DraftEntry entry) {
        return new DraftEntryResponse(entry.title(), entry.text(), entry.source().value(),
                entry.evidence().stream().map(DraftEvidenceResponse::of).toList());
    }
}
