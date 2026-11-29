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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Chapter four, from what the team recorded or confirmed and nothing inferred (#1468): local-national status for the
 * localisation figures, citizenship by country, and gender by level. Every group smaller than {@link #SMALLEST_GROUP}
 * folds into {@link #OTHER_GROUP} before it leaves the server, so no figure singles anybody out.
 */
@Component
class DiversityReporter {

    static final int SMALLEST_GROUP = 3;
    static final String OTHER_GROUP = "Other / fewer than 3";

    private final ReportSettings caps;

    DiversityReporter(LightMoveProperties properties) {
        this.caps = properties.report();
    }

    DiversityDto report(ReportSources sources) {
        List<ExecutiveRow> executives = sources.executives();
        Map<Seniority, List<ExecutiveRow>> byLevel = byLevel(executives);
        List<Seniority> mappedLevels = Arrays.stream(Seniority.values()).filter(byLevel::containsKey).toList();

        List<LocalNationalLevelDto> localByLevel = mappedLevels.stream()
                .map(level -> new LocalNationalLevelDto(level.value(), splitOf(byLevel.get(level))))
                .toList();
        GenderFold gender = genderByLevel(mappedLevels, byLevel);
        List<ExecutiveRow> unplaced = executives.stream().filter(row -> row.seniority() == null).toList();
        return new DiversityDto(mappedLevels.stream().map(Seniority::value).toList(), SMALLEST_GROUP, OTHER_GROUP,
                splitOf(executives), localByLevel, nationalities(executives),
                (int) executives.stream().filter(row -> row.nationality() == null).count(),
                gender.rows(), genderSplitOf(executives), genderSplitOf(unplaced),
                (int) executives.stream().filter(row -> row.gender() == null).count(), gender.heldBack());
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
     * so does any beyond the cap — that row is then plain "Other", since some of what it holds is not small.
     */
    private List<NationalityRowDto> nationalities(List<ExecutiveRow> executives) {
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
        if (!folded.isEmpty()) {
            boolean onlySmall = folded.stream().allMatch(code -> byCountry.of(code) < SMALLEST_GROUP);
            rows.add(new NationalityRowDto(null, onlySmall ? OTHER_GROUP : ReportVocabulary.OTHER,
                    byCountry.outside(named), true, folded.size()));
        }
        return rows;
    }

    /**
     * Each mapped level's split over the rows that carry a gender. A level with fewer than {@link #SMALLEST_GROUP}
     * recorded joins one folded row; a fold still under it is held back and only counted. A level nobody recorded
     * answers three zeros rather than being left out, so the chapter can say it is unmeasured.
     */
    private static GenderFold genderByLevel(List<Seniority> levels, Map<Seniority, List<ExecutiveRow>> byLevel) {
        List<GenderLevelRowDto> rows = new ArrayList<>();
        List<GenderLevelRowDto> small = new ArrayList<>();
        for (Seniority level : levels) {
            List<ExecutiveRow> here = byLevel.get(level);
            GenderLevelRowDto row = new GenderLevelRowDto(level.value(), count(here, Gender.FEMALE),
                    count(here, Gender.MALE), count(here, Gender.OTHER), List.of());
            int recorded = recordedIn(row);
            if (recorded > 0 && recorded < SMALLEST_GROUP) {
                small.add(row);
            } else {
                rows.add(row);
            }
        }
        int folded = small.stream().mapToInt(DiversityReporter::recordedIn).sum();
        if (folded < SMALLEST_GROUP) {
            return new GenderFold(rows, folded);
        }
        rows.add(new GenderLevelRowDto(OTHER_GROUP, small.stream().mapToInt(GenderLevelRowDto::female).sum(),
                small.stream().mapToInt(GenderLevelRowDto::male).sum(),
                small.stream().mapToInt(GenderLevelRowDto::other).sum(),
                small.stream().map(GenderLevelRowDto::level).toList()));
        return new GenderFold(rows, 0);
    }

    private static int recordedIn(GenderLevelRowDto row) {
        return row.female() + row.male() + row.other();
    }

    private static Map<Seniority, List<ExecutiveRow>> byLevel(List<ExecutiveRow> executives) {
        return executives.stream()
                .filter(row -> row.seniority() != null)
                .collect(Collectors.groupingBy(ExecutiveRow::seniority));
    }

    private static GenderSplitDto genderSplitOf(List<ExecutiveRow> rows) {
        return new GenderSplitDto(count(rows, Gender.FEMALE), count(rows, Gender.MALE), count(rows, Gender.OTHER));
    }

    private static int count(List<ExecutiveRow> executives, Gender gender) {
        return (int) executives.stream().filter(row -> row.gender() == gender).count();
    }

    private record GenderFold(List<GenderLevelRowDto> rows, int heldBack) {}
}
