package app.lightmove.api.candidate.dto;

import app.lightmove.api.candidate.constant.AiDraftAvailability;
import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.candidate.constant.ScorecardStatus;
import app.lightmove.api.candidate.model.CandidateScorecard;
import app.lightmove.api.candidate.model.EvidenceSourceNames;
import app.lightmove.api.candidate.model.ScorecardReport;
import app.lightmove.api.candidate.model.ScorecardTally;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A consultant's assessment of one executive, read against the brief as it stands. Staff-only. {@code version}
 * is null until the first save, and goes back with the next one.
 *
 * @param reportAiDrafted the report sections still holding the AI's draft untouched
 * @param reportEvidence  by section, what each AI-drafted one rests on, or that it could not be drafted; a section
 *                        with neither is left out
 * @param aiDraftedAt     when the AI last drafted it, null when it never has
 * @param aiDrafting      whether Assess with AI would draft anything: {@code open}, {@code nothing_left} or
 *                        {@code nothing_new} (all it could draft it has read, and nothing has been filed since)
 */
public record CandidateScorecardResponse(
        String status,
        Long version,
        int overall,
        int scoredCount,
        int criteriaCount,
        List<ScorecardPanelResponse> panels,
        List<ScorecardCriterionResponse> retired,
        ScorecardReportDto report,
        List<String> reportAiDrafted,
        Map<String, ReportSectionEvidenceResponse> reportEvidence,
        Instant aiDraftedAt,
        Instant updatedAt,
        String updatedByName,
        Instant reviewedAt,
        String reviewedByName,
        String aiDrafting
) {

    public static CandidateScorecardResponse of(CandidateScorecard scorecard, ScorecardTally tally,
                                                String updatedByName, String reviewedByName,
                                                EvidenceSourceNames names, AiDraftAvailability aiDrafting) {
        ScorecardStatus status = scorecard == null ? ScorecardStatus.DRAFT : scorecard.getStatus();
        ScorecardReport report = scorecard == null ? ScorecardReport.empty() : scorecard.getReport();
        Set<String> aiDrafted = scorecard == null ? Set.of() : scorecard.getAiDrafted();
        return new CandidateScorecardResponse(
                status.value(),
                scorecard == null ? null : scorecard.getVersion(),
                tally.overall(),
                tally.scoredCount(),
                tally.criteriaCount(),
                tally.panels().stream().map(panel -> ScorecardPanelResponse.of(panel, aiDrafted, names)).toList(),
                tally.retired().stream()
                        .map(score -> ScorecardCriterionResponse.retired(score, aiDrafted, names))
                        .toList(),
                ScorecardReportDto.of(report),
                Arrays.stream(ScorecardReportSection.values())
                        .filter(section -> aiDrafted.contains(CandidateScorecard.draftKeyOf(section)))
                        .map(ScorecardReportSection::value)
                        .toList(),
                reportEvidenceOf(report, names),
                scorecard == null ? null : scorecard.getAiDraftedAt(),
                scorecard == null ? null : scorecard.getUpdatedAt(),
                updatedByName,
                scorecard == null ? null : scorecard.getReviewedAt(),
                reviewedByName,
                aiDrafting.value());
    }

    private static Map<String, ReportSectionEvidenceResponse> reportEvidenceOf(ScorecardReport report,
                                                                               EvidenceSourceNames names) {
        Map<String, ReportSectionEvidenceResponse> bySection = new LinkedHashMap<>();
        report.evidence().forEach(evidence -> bySection.put(evidence.section().value(),
                ReportSectionEvidenceResponse.of(evidence, names)));
        return bySection;
    }
}
