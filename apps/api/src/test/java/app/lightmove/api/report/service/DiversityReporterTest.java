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
import app.lightmove.api.report.dto.LocalNationalSplitDto;
import app.lightmove.api.report.dto.NationalityRowDto;
import app.lightmove.api.report.model.ExecutiveRow;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Chapter four counts only what the team recorded, and folds every group smaller than three before it leaves. */
class DiversityReporterTest {

    @Test
    @DisplayName("local-national status is counted as confirmed, with the unconfirmed counted apart and per level")
    void localNationalStatusIsCountedAsConfirmed() {
        DiversityDto diversity = report(
                local(LocalNational.UAE_NATIONAL, "C-Suite"), local(LocalNational.UAE_NATIONAL, "N-1"),
                local(LocalNational.KSA_NATIONAL, "N-1"), local(LocalNational.OTHER_GCC_NATIONAL, null),
                local(LocalNational.NOT_LOCAL_NATIONAL, "C-Suite"), local(null, "C-Suite"), local(null, null));

        assertThat(diversity.localNationals()).isEqualTo(new LocalNationalSplitDto(2, 1, 1, 1, 2));
        assertThat(diversity.levels()).containsExactly("C-Suite", "N-1");
        assertThat(diversity.localNationalByLevel().get(0).split()).isEqualTo(new LocalNationalSplitDto(1, 0, 0, 1, 1));
        assertThat(diversity.localNationalByLevel().get(1).split()).isEqualTo(new LocalNationalSplitDto(1, 1, 0, 0, 0));
    }

    @Test
    @DisplayName("citizenship is named by country, and countries with fewer than three fold into one row")
    void smallCountriesFold() {
        DiversityDto diversity = report(
                citizen("AE"), citizen("AE"), citizen("AE"), citizen("AE"),
                citizen("IN"), citizen("IN"), citizen("IN"),
                citizen("EG"), citizen("EG"), citizen("GB"), citizen(null));

        assertThat(diversity.nationalities()).extracting(NationalityRowDto::nationality)
                .containsExactly("United Arab Emirates", "India", "Other / fewer than 3");
        NationalityRowDto folded = diversity.nationalities().get(2);
        assertThat(folded.countryCode()).isNull();
        assertThat(folded.folded()).isTrue();
        assertThat(folded.total()).isEqualTo(3);
        assertThat(folded.countries()).isEqualTo(2);
        assertThat(diversity.nationalityUnrecorded()).isEqualTo(1);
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
    @DisplayName("a level with fewer than three genders recorded folds with the others, and a fold under three is held back")
    void smallLevelsFoldOrAreHeldBack() {
        DiversityDto folded = report(
                gendered(Gender.FEMALE, "C-Suite"), gendered(Gender.MALE, "C-Suite"), gendered(Gender.MALE, "C-Suite"),
                gendered(Gender.FEMALE, "N-1"), gendered(Gender.MALE, "N-2"), gendered(Gender.MALE, "N-2"),
                gendered(null, "Board"));

        assertThat(folded.genderByLevel()).extracting(GenderLevelRowDto::level)
                .containsExactly("Board", "C-Suite", "Other / fewer than 3");
        GenderLevelRowDto other = folded.genderByLevel().get(2);
        assertThat(other.foldedLevels()).containsExactly("N-1", "N-2");
        assertThat(other.female()).isEqualTo(1);
        assertThat(other.male()).isEqualTo(2);
        assertThat(folded.genderHeldBack()).isZero();
        assertThat(folded.genderRecorded().female()).isEqualTo(2);
        assertThat(folded.genderUnrecorded()).isEqualTo(1);

        DiversityDto heldBack = report(
                gendered(Gender.FEMALE, "C-Suite"), gendered(Gender.MALE, "C-Suite"), gendered(Gender.MALE, "C-Suite"),
                gendered(Gender.FEMALE, "N-1"));

        assertThat(heldBack.genderByLevel()).extracting(GenderLevelRowDto::level).containsExactly("C-Suite");
        assertThat(heldBack.genderHeldBack()).isEqualTo(1);
    }

    private static DiversityDto report(ExecutiveRow... executives) {
        ReportSettings caps = new ReportSettings(2000, 5000, 6, 8, 11, 3, 12, 250);
        return new DiversityReporter(capped(caps)).report(sources(List.of(), List.of(executives)));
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
