package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.dto.CandidateScorecardResponse;
import app.lightmove.api.candidate.dto.ScorecardCriterionResponse;
import app.lightmove.api.candidate.dto.ScorecardPanelResponse;
import app.lightmove.api.candidate.dto.ScorecardReportDto;
import app.lightmove.api.confidentialreport.constant.ReportLabel;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.CvFacts;
import app.lightmove.api.confidentialreport.model.DraftEntry;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportNarrative;
import app.lightmove.api.confidentialreport.model.ReportPosition;
import app.lightmove.api.confidentialreport.model.ReportSources;
import app.lightmove.api.confidentialreport.model.ReportStudy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** A settled draft made into the report a template draws, with the package and scores as they are now. */
class ReportAssemblerTest {

    private static final ReportPosition POSITION = new ReportPosition("Chief Financial Officer", "Business unit",
            "Group Finance");
    private static final ReportConsultant CREATOR = new ReportConsultant("Yara Haddad", "Partner",
            "yara@firm.example", "+971 4 555 0142");

    @Test
    @DisplayName("every detail row a report lists has a label of its own")
    void everyDetailRowHasItsLabel() {
        assertThat(ReportAssembler.DETAIL_ROWS.stream().map(ReportLabel::detailOf)).doesNotHaveDuplicates()
                .hasSameSizeAs(ReportAssembler.DETAIL_ROWS);
    }

    @Test
    @DisplayName("the package and the competency scores are read as they are now, never from the draft")
    void packageAndScoresAreLive() {
        ReportSources sources = new ReportSourcesFixture().sources();
        ReportDraft draft = ReportDraftBuilder.build(sources, CvFacts.NONE, ReportNarrative.NONE);

        ConfidentialReport report = ReportAssembler.assemble(LocalDate.of(2026, 10, 4), draft, POSITION, CREATOR,
                sources.candidate().compensation(), scorecard(7), null);

        assertThat(report.pay().baseSalary()).isEqualTo(1_450_000L);
        assertThat(report.pay().expectedTotalPackage()).isEqualTo(4_000_000L);
        assertThat(report.competencies().overall()).isEqualByComparingTo("42.0");
        assertThat(report.competencies().groups()).singleElement().satisfies(group -> {
            assertThat(group.label()).isEqualTo("Technical");
            assertThat(group.competencies().getFirst().weightPercent()).isEqualTo(35);
            assertThat(group.competencies().getFirst().score()).isEqualByComparingTo(BigDecimal.valueOf(7));
        });
        assertThat(report.career()).first().satisfies(employer -> {
            assertThat(employer.span()).isEqualTo("2015 – Present");
            assertThat(employer.roles()).hasSize(2);
        });
        assertThat(report.consultant().phone()).isEqualTo("+971 4 555 0142");
    }

    @Test
    @DisplayName("an assessment that has scored nothing leaves the competency section out")
    void anUnscoredAssessmentIsLeftOut() {
        ReportSources sources = new ReportSourcesFixture().sources();
        ReportDraft draft = ReportDraftBuilder.build(sources, CvFacts.NONE, ReportNarrative.NONE);

        assertThat(ReportAssembler.assemble(LocalDate.of(2026, 10, 4), draft, POSITION, CREATOR, null,
                scorecard(null), null).competencies()).isNull();
    }

    @Test
    @DisplayName("a study's last part is its dates only when it holds a year, or says present, now or current")
    void aStudysDatesAreReadOffItsLine() {
        assertThat(ReportAssembler.studiesOf(List.of(
                new DraftEntry("London Business School", "Executive MBA · 2015 – 2017", ReportSource.CV, List.of()),
                new DraftEntry("ACCA", "Fellow · Chartered", ReportSource.CV, List.of()),
                new DraftEntry("INSEAD", "INSEAD", ReportSource.CV, List.of()),
                new DraftEntry("PMI", "Knowledge Management", ReportSource.CV, List.of()),
                new DraftEntry("Wharton", "Cohort 3", ReportSource.CV, List.of()),
                new DraftEntry("CFA Institute", "Charterholder · Present", ReportSource.CV, List.of()),
                new DraftEntry("Removed", "", ReportSource.YOU, List.of())))).containsExactly(
                new ReportStudy("2015 – 2017", "London Business School", "Executive MBA"),
                new ReportStudy("", "ACCA", "Fellow · Chartered"),
                new ReportStudy("", "INSEAD", ""),
                new ReportStudy("", "PMI", "Knowledge Management"),
                new ReportStudy("", "Wharton", "Cohort 3"),
                new ReportStudy("Present", "CFA Institute", "Charterholder"));
    }

    private static CandidateScorecardResponse scorecard(Integer score) {
        ScorecardCriterionResponse criterion = new ScorecardCriterionResponse("treasury", "technical", "Treasury",
                null, 35, 35, 21, score, score == null ? 0 : Math.round(score / 10f * 21), null, false, List.of(),
                false);
        return new CandidateScorecardResponse("reviewed", 1L, score == null ? 0 : 42, score == null ? 0 : 1, 1,
                List.of(new ScorecardPanelResponse("technical", 60, score == null ? 0 : 42, null,
                        score == null ? 0 : 1, List.of(criterion))),
                List.of(), new ScorecardReportDto(null, null, null, null, null), List.of(), Map.of(), null, null,
                null, null, null, "open");
    }
}
