package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.ScorecardReportSection;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import org.springframework.modulith.NamedInterface;

/**
 * What one AI-drafted report section rests on, or that the AI was not allowed to draft it: Personality &amp; working
 * style and Motivation are written only from a note or a call (#1469).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@NamedInterface(name = "api", propagate = false)
public record ReportSectionEvidence(ScorecardReportSection section, List<EvidenceSource> sources,
                                    boolean insufficientEvidence) {

    public ReportSectionEvidence {
        sources = sources == null ? List.of() : List.copyOf(sources);
    }

    public static ReportSectionEvidence none(ScorecardReportSection section) {
        return new ReportSectionEvidence(section, List.of(), false);
    }

    public static ReportSectionEvidence lacking(ScorecardReportSection section) {
        return new ReportSectionEvidence(section, List.of(), true);
    }

    public boolean saysNothing() {
        return sources.isEmpty() && !insufficientEvidence;
    }
}
