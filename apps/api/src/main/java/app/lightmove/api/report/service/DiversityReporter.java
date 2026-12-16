package app.lightmove.api.report.service;

import app.lightmove.api.candidate.constant.Gender;
import app.lightmove.api.candidate.constant.LocalNational;
import app.lightmove.api.common.constant.Seniority;
import app.lightmove.api.common.location.service.Nationalities;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.config.ReportSettings;
import app.lightmove.api.report.dto.DiversityDto;
import app.lightmove.api.report.dto.GenderLevelRowDto;
import app.lightmove.api.report.dto.GenderSplitDto;
import app.lightmove.api.report.dto.LocalNationalLevelDto;
import app.lightmove.api.report.dto.LocalNationalSplitDto;
import app.lightmove.api.report.dto.NationalityRowDto;
import app.lightmove.api.report.model.ExecutiveRow;
import app.lightmove.api.report.model.ReportSources;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Chapter four, from what the team recorded or confirmed and nothing inferred (#1468). A client seat reads it beside
 * every name and level, so each group is sorted by {@link DemographicGroups} and every total adds up shown cells only:
 * no subtraction gives a held-back group back.
 */
@Component
class DiversityReporter {

    static final int SMALLEST_GROUP = SmallGroups.SMALLEST_SHOWN;
    static final String OTHER_GROUP = "Other / fewer than 3";

    private final ReportSettings caps;

    DiversityReporter(LightMoveProperties properties) {
        this.caps = properties.report();
    }

    DiversityDto report(ReportSources sources) {
        List<ExecutiveRow> executives = sources.executives();
        DemographicGroups local = DemographicGroups.of(executives, DemographicGroups::localNationalCells);
        DemographicGroups gender = DemographicGroups.of(executives, DemographicGroups::genderCells);
        NationalityMix nationalities = nationalities(executives);
        return new DiversityDto(local.levels().stream().map(Seniority::value).toList(), SMALLEST_GROUP, OTHER_GROUP,
                splitOf(local.shownRows()), localNationalByLevel(local), local.heldBack(), nationalities.rows(),
                (int) executives.stream().filter(row -> row.nationality() == null).count(), nationalities.heldBack(),
                genderByLevel(gender), genderSplitOf(gender.shownRows()),
                gender.isUnplacedShown() ? genderSplitOf(gender.unplaced()) : null,
                (int) executives.stream().filter(row -> row.gender() == null).count(), gender.heldBack());
    }

    private static List<LocalNationalLevelDto> localNationalByLevel(DemographicGroups local) {
        List<LocalNationalLevelDto> rows = new ArrayList<>(local.levels().stream()
                .filter(local::isShownAlone)
                .map(level -> new LocalNationalLevelDto(level.value(), splitOf(local.at(level)), List.of()))
                .toList());
        if (!local.folded().isEmpty()) {
            rows.add(new LocalNationalLevelDto(OTHER_GROUP, splitOf(local.foldedRows()), tokensOf(local.folded())));
        }
        return rows;
    }

    private static LocalNationalSplitDto splitOf(List<ExecutiveRow> rows) {
        return new LocalNationalSplitDto(count(rows, LocalNational.UAE_NATIONAL),
                count(rows, LocalNational.KSA_NATIONAL), count(rows, LocalNational.OTHER_GCC_NATIONAL),
                count(rows, LocalNational.NOT_LOCAL_NATIONAL),
                (int) rows.stream().filter(row -> row.localNational() == null).count());
    }

    private static int count(List<ExecutiveRow> rows, LocalNational status) {
        return (int) rows.stream().filter(row -> row.localNational() == status).count();
    }

    /**
     * Citizenship by country, largest first. A country with fewer than {@link #SMALLEST_GROUP} folds into one row, and
     * so does any beyond the cap — that row is then plain "Other", since some of what it holds is not small. A fold
     * still under {@link #SMALLEST_GROUP} is held back.
     */
    private NationalityMix nationalities(List<ExecutiveRow> executives) {
        Tally<String> byCountry = new Tally<>();
        executives.stream().map(ExecutiveRow::nationality).filter(Objects::nonNull).forEach(byCountry::add);
        List<String> ranked = byCountry.top(Integer.MAX_VALUE);
        List<String> named = ranked.stream()
                .filter(code -> byCountry.of(code) >= SMALLEST_GROUP)
                .limit(caps.maxNationalities())
                .toList();
        List<NationalityRowDto> rows = new ArrayList<>(named.stream()
                .map(code -> new NationalityRowDto(code, Objects.requireNonNullElse(Nationalities.nameOf(code), code),
                        byCountry.of(code), false, 1))
                .toList());
        List<String> folded = ranked.stream().filter(code -> !named.contains(code)).toList();
        int foldedTotal = byCountry.outside(named);
        if (SmallGroups.tooSmallToShow(foldedTotal)) {
            return new NationalityMix(rows, foldedTotal);
        }
        if (!folded.isEmpty()) {
            boolean onlySmall = folded.stream().allMatch(code -> byCountry.of(code) < SMALLEST_GROUP);
            rows.add(new NationalityRowDto(null, onlySmall ? OTHER_GROUP : ReportVocabulary.OTHER, foldedTotal, true,
                    folded.size()));
        }
        return new NationalityMix(rows, 0);
    }

    /**
     * Each level shown alone, then the fold of the small ones. A level nobody recorded answers three zeros rather than
     * being left out, so the chapter can say it is unmeasured.
     */
    private static List<GenderLevelRowDto> genderByLevel(DemographicGroups gender) {
        List<GenderLevelRowDto> rows = new ArrayList<>(gender.levels().stream()
                .filter(gender::isShownAlone)
                .map(level -> genderRowOf(level.value(), gender.at(level), List.of()))
                .toList());
        if (!gender.folded().isEmpty()) {
            rows.add(genderRowOf(OTHER_GROUP, gender.foldedRows(), tokensOf(gender.folded())));
        }
        return rows;
    }

    private static GenderLevelRowDto genderRowOf(String label, List<ExecutiveRow> rows, List<String> foldedLevels) {
        return new GenderLevelRowDto(label, count(rows, Gender.FEMALE), count(rows, Gender.MALE),
                count(rows, Gender.OTHER), foldedLevels);
    }

    private static GenderSplitDto genderSplitOf(List<ExecutiveRow> rows) {
        return new GenderSplitDto(count(rows, Gender.FEMALE), count(rows, Gender.MALE), count(rows, Gender.OTHER));
    }

    private static int count(List<ExecutiveRow> executives, Gender gender) {
        return (int) executives.stream().filter(row -> row.gender() == gender).count();
    }

    private static List<String> tokensOf(List<Seniority> levels) {
        return levels.stream().map(Seniority::value).toList();
    }

    private record NationalityMix(List<NationalityRowDto> rows, int heldBack) {}
}
