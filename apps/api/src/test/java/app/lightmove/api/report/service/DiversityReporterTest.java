package app.lightmove.api.report.service;

import static app.lightmove.api.report.service.ReportFixtures.capped;
import static app.lightmove.api.report.service.ReportFixtures.executive;
import static app.lightmove.api.report.service.ReportFixtures.sources;
import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.Gender;
import app.lightmove.api.candidate.constant.LocalNational;
import app.lightmove.api.candidate.model.PersonDemographics;
import app.lightmove.api.core.config.ReportSettings;
import app.lightmove.api.report.dto.DiversityDto;
import app.lightmove.api.report.dto.GenderLevelRowDto;
import app.lightmove.api.report.dto.GenderSplitDto;
import app.lightmove.api.report.dto.LocalNationalLevelDto;
import app.lightmove.api.report.dto.LocalNationalSplitDto;
import app.lightmove.api.report.dto.NationalityRowDto;
import app.lightmove.api.report.model.ExecutiveRow;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Chapter four counts only what the team recorded, under one small-group rule, and every total adds up shown cells:
 * each test subtracts what a client seat can see and finds nothing held back.
 */
class DiversityReporterTest {

    @Test
    @DisplayName("a level shows its local-national split alone only when every cell, not confirmed included, is 0 or 3+")
    void localNationalLevelsFoldUnderTheRule() {
        List<ExecutiveRow> rows = new ArrayList<>();
        rows.addAll(times(3, local(LocalNational.UAE_NATIONAL, "C-Suite")));
        rows.addAll(times(3, local(LocalNational.NOT_LOCAL_NATIONAL, "C-Suite")));
        rows.add(local(LocalNational.KSA_NATIONAL, "N-1"));
        rows.addAll(times(2, local(null, "N-1")));
        rows.addAll(times(2, local(LocalNational.KSA_NATIONAL, "N-2")));
        rows.add(local(null, "N-2"));
        rows.add(local(LocalNational.OTHER_GCC_NATIONAL, null));
        DiversityDto diversity = report(rows);

        assertThat(diversity.levels()).containsExactly("C-Suite", "N-1", "N-2");
        assertThat(diversity.localNationalByLevel()).extracting(LocalNationalLevelDto::level)
                .containsExactly("C-Suite", "Other / fewer than 3");
        LocalNationalLevelDto fold = diversity.localNationalByLevel().get(1);
        assertThat(fold.foldedLevels()).containsExactly("N-1", "N-2");
        assertThat(fold.split()).isEqualTo(new LocalNationalSplitDto(0, 3, 0, 0, 3));
        assertThat(diversity.localNationals()).isEqualTo(new LocalNationalSplitDto(3, 3, 0, 3, 3));
        assertThat(diversity.localNationalHeldBack()).as("the one executive at no level").isEqualTo(1);
        assertThat(minus(diversity.localNationals(), diversity.localNationalByLevel()))
                .as("the total less the rows gives no held-back status back")
                .isEqualTo(new LocalNationalSplitDto(0, 0, 0, 0, 0));
    }

    @Test
    @DisplayName("one executive's status at a level of their own is held back, and no total gives it away")
    void aLoneStatusIsHeldBack() {
        List<ExecutiveRow> rows = new ArrayList<>();
        rows.addAll(times(3, local(LocalNational.KSA_NATIONAL, "N-1")));
        rows.addAll(times(3, local(null, "N-1")));
        rows.add(local(LocalNational.UAE_NATIONAL, "Board"));
        DiversityDto diversity = report(rows);

        assertThat(diversity.localNationalByLevel()).extracting(LocalNationalLevelDto::level).containsExactly("N-1");
        assertThat(diversity.localNationals().uaeNationals()).isZero();
        assertThat(diversity.localNationalHeldBack()).isEqualTo(1);
        assertThat(minus(diversity.localNationals(), diversity.localNationalByLevel()))
                .isEqualTo(new LocalNationalSplitDto(0, 0, 0, 0, 0));
    }

    @Test
    @DisplayName("citizenship is named by country, and countries with fewer than three fold into one row")
    void smallCountriesFold() {
        DiversityDto diversity = report(List.of(
                citizen("AE"), citizen("AE"), citizen("AE"), citizen("AE"),
                citizen("IN"), citizen("IN"), citizen("IN"),
                citizen("EG"), citizen("EG"), citizen("GB"), citizen(null)));

        assertThat(diversity.nationalities()).extracting(NationalityRowDto::nationality)
                .containsExactly("United Arab Emirates", "India", "Other / fewer than 3");
        NationalityRowDto folded = diversity.nationalities().get(2);
        assertThat(folded.countryCode()).isNull();
        assertThat(folded.folded()).isTrue();
        assertThat(folded.total()).isEqualTo(3);
        assertThat(folded.countries()).isEqualTo(2);
        assertThat(diversity.nationalityUnrecorded()).isEqualTo(1);
        assertThat(diversity.nationalityHeldBack()).isZero();
    }

    @Test
    @DisplayName("a fold of fewer than three citizenships is held back rather than drawn")
    void aSmallCitizenshipFoldIsHeldBack() {
        DiversityDto diversity = report(List.of(citizen("AE"), citizen("AE"), citizen("AE"), citizen("GB")));

        assertThat(diversity.nationalities()).extracting(NationalityRowDto::nationality)
                .containsExactly("United Arab Emirates");
        assertThat(diversity.nationalityHeldBack()).isEqualTo(1);
    }

    @Test
    @DisplayName("past the cap the fold holds groups that are not small, so it is plain Other")
    void foldPastTheCapIsOther() {
        DiversityDto diversity = new DiversityReporter(capped(new ReportSettings(2000, 5000, 6, 8, 1, 3, 12, 250)))
                .report(sources(List.of(), List.of(citizen("AE"), citizen("AE"), citizen("AE"),
                        citizen("SA"), citizen("SA"), citizen("SA"))));

        assertThat(diversity.nationalities()).extracting(NationalityRowDto::nationality)
                .containsExactly("United Arab Emirates", "Other");
    }

    @Test
    @DisplayName("two men and one woman at a level is no level to show alone: it folds with another small one")
    void aSmallCellInsideALevelFolds() {
        List<ExecutiveRow> rows = new ArrayList<>();
        rows.addAll(times(3, gendered(Gender.FEMALE, "Board")));
        rows.addAll(times(3, gendered(Gender.MALE, "Board")));
        rows.add(gendered(Gender.FEMALE, "C-Suite"));
        rows.addAll(times(2, gendered(Gender.MALE, "C-Suite")));
        rows.addAll(times(2, gendered(Gender.FEMALE, "N-1")));
        rows.add(gendered(Gender.MALE, "N-1"));
        rows.add(gendered(null, "N-2"));
        DiversityDto diversity = report(rows);

        assertThat(diversity.genderByLevel()).extracting(GenderLevelRowDto::level)
                .containsExactly("Board", "N-2", "Other / fewer than 3");
        GenderLevelRowDto fold = diversity.genderByLevel().get(2);
        assertThat(fold.foldedLevels()).containsExactly("C-Suite", "N-1");
        assertThat(List.of(fold.female(), fold.male(), fold.other())).containsExactly(3, 3, 0);
        assertThat(diversity.genderHeldBack()).isZero();
        assertThat(diversity.genderRecorded()).isEqualTo(new GenderSplitDto(6, 6, 0));
        assertThat(diversity.genderUnrecorded()).isEqualTo(1);
    }

    @Test
    @DisplayName("a held-back level is counted in no total, so the overall less the rows gives nobody's gender back")
    void heldBackGenderCannotBeSubtractedBackOut() {
        List<ExecutiveRow> rows = new ArrayList<>();
        rows.addAll(times(3, gendered(Gender.FEMALE, "N-1")));
        rows.addAll(times(3, gendered(Gender.MALE, "N-1")));
        rows.add(gendered(Gender.FEMALE, "Board"));
        rows.addAll(times(2, gendered(Gender.MALE, "C-Suite")));
        rows.add(gendered(Gender.FEMALE, null));
        DiversityDto diversity = report(rows);

        assertThat(diversity.genderByLevel()).extracting(GenderLevelRowDto::level).containsExactly("N-1");
        assertThat(diversity.genderWithoutLevel()).as("one gender at no level").isNull();
        assertThat(diversity.genderHeldBack()).isEqualTo(4);
        assertThat(diversity.genderRecorded()).isEqualTo(new GenderSplitDto(3, 3, 0));
        assertThat(minus(diversity.genderRecorded(), diversity.genderByLevel(), diversity.genderWithoutLevel()))
                .isEqualTo(new GenderSplitDto(0, 0, 0));
    }

    @Test
    @DisplayName("genders at no level are shown apart, and counted overall, once they clear the rule")
    void genderWithoutALevelIsShownOnceItClearsTheRule() {
        List<ExecutiveRow> rows = new ArrayList<>(times(3, gendered(Gender.FEMALE, null)));
        rows.add(gendered(null, null));
        DiversityDto diversity = report(rows);

        assertThat(diversity.genderWithoutLevel()).isEqualTo(new GenderSplitDto(3, 0, 0));
        assertThat(diversity.genderRecorded()).isEqualTo(new GenderSplitDto(3, 0, 0));
        assertThat(diversity.genderHeldBack()).isZero();
    }

    private static LocalNationalSplitDto minus(LocalNationalSplitDto total, List<LocalNationalLevelDto> rows) {
        return new LocalNationalSplitDto(
                total.uaeNationals() - rows.stream().mapToInt(row -> row.split().uaeNationals()).sum(),
                total.ksaNationals() - rows.stream().mapToInt(row -> row.split().ksaNationals()).sum(),
                total.otherGccNationals() - rows.stream().mapToInt(row -> row.split().otherGccNationals()).sum(),
                total.notLocalNationals() - rows.stream().mapToInt(row -> row.split().notLocalNationals()).sum(),
                total.notConfirmed() - rows.stream().mapToInt(row -> row.split().notConfirmed()).sum());
    }

    private static GenderSplitDto minus(GenderSplitDto total, List<GenderLevelRowDto> rows, GenderSplitDto unplaced) {
        GenderSplitDto none = unplaced == null ? new GenderSplitDto(0, 0, 0) : unplaced;
        return new GenderSplitDto(
                total.female() - rows.stream().mapToInt(GenderLevelRowDto::female).sum() - none.female(),
                total.male() - rows.stream().mapToInt(GenderLevelRowDto::male).sum() - none.male(),
                total.other() - rows.stream().mapToInt(GenderLevelRowDto::other).sum() - none.other());
    }

    private static DiversityDto report(List<ExecutiveRow> executives) {
        ReportSettings caps = new ReportSettings(2000, 5000, 6, 8, 11, 3, 12, 250);
        return new DiversityReporter(capped(caps)).report(sources(List.of(), executives));
    }

    private static List<ExecutiveRow> times(int count, ExecutiveRow row) {
        List<ExecutiveRow> rows = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            rows.add(executive("Someone", null, row.executive().seniority(), null, row.demographics(),
                    Instant.EPOCH));
        }
        return rows;
    }

    private static ExecutiveRow local(LocalNational status, String seniority) {
        return executive("Someone", null, seniority, null, new PersonDemographics(status, null, null), Instant.EPOCH);
    }

    private static ExecutiveRow citizen(String code) {
        return executive("Someone", null, "N-1", null, new PersonDemographics(null, code, null), Instant.EPOCH);
    }

    private static ExecutiveRow gendered(Gender gender, String seniority) {
        return executive("Someone", null, seniority, null, new PersonDemographics(null, null, gender), Instant.EPOCH);
    }
}
