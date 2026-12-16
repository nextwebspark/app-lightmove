package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.ScorecardReportSection;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.modulith.NamedInterface;

/**
 * The written half of an assessment: five sections, each a consultant's words, the AI's draft, or nothing yet.
 *
 * @param evidence what each AI-drafted section rests on, or that it could not be drafted; a section with neither
 *                 has no entry
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@NamedInterface(name = "api", propagate = false)
public record ScorecardReport(
        String careerSummary,
        String coreValue,
        String concerns,
        String workingStyle,
        String motivation,
        List<ReportSectionEvidence> evidence
) {

    public ScorecardReport {
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
    }

    public ScorecardReport(String careerSummary, String coreValue, String concerns, String workingStyle,
                           String motivation) {
        this(careerSummary, coreValue, concerns, workingStyle, motivation, List.of());
    }

    public static ScorecardReport empty() {
        return new ScorecardReport(null, null, null, null, null);
    }

    public String textOf(ScorecardReportSection section) {
        return switch (section) {
            case CAREER_SUMMARY -> careerSummary;
            case CORE_VALUE -> coreValue;
            case CONCERNS -> concerns;
            case WORKING_STYLE -> workingStyle;
            case MOTIVATION -> motivation;
        };
    }

    public ReportSectionEvidence evidenceOf(ScorecardReportSection section) {
        return evidence.stream()
                .filter(entry -> entry.section() == section)
                .findFirst()
                .orElseGet(() -> ReportSectionEvidence.none(section));
    }

    public ScorecardReport withText(ScorecardReportSection section, String text) {
        return new ScorecardReport(
                section == ScorecardReportSection.CAREER_SUMMARY ? text : careerSummary,
                section == ScorecardReportSection.CORE_VALUE ? text : coreValue,
                section == ScorecardReportSection.CONCERNS ? text : concerns,
                section == ScorecardReportSection.WORKING_STYLE ? text : workingStyle,
                section == ScorecardReportSection.MOTIVATION ? text : motivation,
                evidence);
    }

    public ScorecardReport withEvidence(ReportSectionEvidence sectionEvidence) {
        List<ReportSectionEvidence> next = new ArrayList<>(evidence.stream()
                .filter(entry -> entry.section() != sectionEvidence.section())
                .toList());
        if (!sectionEvidence.saysNothing()) {
            next.add(sectionEvidence);
        }
        next.sort((left, right) -> left.section().compareTo(right.section()));
        return new ScorecardReport(careerSummary, coreValue, concerns, workingStyle, motivation, next);
    }
}
