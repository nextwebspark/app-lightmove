package app.lightmove.api.candidate.dto;

import app.lightmove.api.candidate.model.EvidenceSourceNames;
import app.lightmove.api.candidate.model.ReportSectionEvidence;
import java.util.List;

/** What an AI-drafted report section rests on, or that the AI had too little evidence to draft it. */
public record ReportSectionEvidenceResponse(List<EvidenceSourceResponse> sources, boolean insufficientEvidence) {

    static ReportSectionEvidenceResponse of(ReportSectionEvidence evidence, EvidenceSourceNames names) {
        return new ReportSectionEvidenceResponse(EvidenceSourceResponse.listOf(evidence.sources(), names),
                evidence.insufficientEvidence());
    }
}
