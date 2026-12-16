package app.lightmove.api.report.service;

import app.lightmove.api.candidate.constant.Gender;
import app.lightmove.api.candidate.constant.LocalNational;
import app.lightmove.api.common.constant.Seniority;
import app.lightmove.api.report.model.ExecutiveRow;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * One background value's groups — each mapped level, and the executives at none — sorted under {@link SmallGroups}:
 * shown alone, folded together, or held back and only counted. Chapters two and four read the same sorting.
 */
final class DemographicGroups {

    private final Map<Seniority, List<ExecutiveRow>> byLevel;
    private final List<ExecutiveRow> unplaced;
    private final Function<List<ExecutiveRow>, long[]> cellsOf;
    private final List<Seniority> shownAlone = new ArrayList<>();
    private final List<Seniority> folded = new ArrayList<>();
    private final boolean unplacedShown;
    private final int heldBack;

    private DemographicGroups(List<ExecutiveRow> executives, Function<List<ExecutiveRow>, long[]> cellsOf) {
        this.cellsOf = cellsOf;
        this.byLevel = new EnumMap<>(Seniority.class);
        this.unplaced = new ArrayList<>();
        for (ExecutiveRow row : executives) {
            if (row.seniority() == null) {
                unplaced.add(row);
            } else {
                byLevel.computeIfAbsent(row.seniority(), ignored -> new ArrayList<>()).add(row);
            }
        }
        List<Seniority> small = new ArrayList<>();
        byLevel.forEach((level, rows) -> (SmallGroups.tooSmallToShow(cellsOf.apply(rows)) ? small : shownAlone)
                .add(level));
        // A fold of one level is that level again, so it can only be shown once two or more small ones add up.
        boolean foldShown = !small.isEmpty() && !SmallGroups.tooSmallToShow(cellsOf.apply(rowsAt(small)));
        int counted = 0;
        if (foldShown) {
            folded.addAll(small);
        } else {
            counted += sum(cellsOf.apply(rowsAt(small)));
        }
        this.unplacedShown = !SmallGroups.tooSmallToShow(cellsOf.apply(unplaced));
        if (!unplacedShown) {
            counted += sum(cellsOf.apply(unplaced));
        }
        this.heldBack = counted;
    }

    static DemographicGroups of(List<ExecutiveRow> executives, Function<List<ExecutiveRow>, long[]> cellsOf) {
        return new DemographicGroups(executives, cellsOf);
    }

    /** Female, male, other: the unrecorded are in no cell. */
    static long[] genderCells(List<ExecutiveRow> rows) {
        return new long[] {count(rows, row -> row.gender() == Gender.FEMALE),
                count(rows, row -> row.gender() == Gender.MALE), count(rows, row -> row.gender() == Gender.OTHER)};
    }

    /** Every status and the not confirmed, which is a cell too: a level's headcount is no secret. */
    static long[] localNationalCells(List<ExecutiveRow> rows) {
        return new long[] {count(rows, row -> row.localNational() == LocalNational.UAE_NATIONAL),
                count(rows, row -> row.localNational() == LocalNational.KSA_NATIONAL),
                count(rows, row -> row.localNational() == LocalNational.OTHER_GCC_NATIONAL),
                count(rows, row -> row.localNational() == LocalNational.NOT_LOCAL_NATIONAL),
                count(rows, row -> row.localNational() == null)};
    }

    /** A hub's own grain: GCC national, confirmed as none, not confirmed. */
    static long[] gccCells(List<ExecutiveRow> rows) {
        return new long[] {count(rows, row -> row.localNational() != null && row.localNational().gcc()),
                count(rows, row -> row.localNational() == LocalNational.NOT_LOCAL_NATIONAL),
                count(rows, row -> row.localNational() == null)};
    }

    List<Seniority> levels() {
        return List.copyOf(byLevel.keySet());
    }

    boolean isShownAlone(Seniority level) {
        return shownAlone.contains(level);
    }

    List<ExecutiveRow> at(Seniority level) {
        return byLevel.getOrDefault(level, List.of());
    }

    /** Empty unless the small levels add up to a fold that is itself big enough to show. */
    List<Seniority> folded() {
        return List.copyOf(folded);
    }

    List<ExecutiveRow> foldedRows() {
        return rowsAt(folded);
    }

    boolean isUnplacedShown() {
        return unplacedShown;
    }

    List<ExecutiveRow> unplaced() {
        return List.copyOf(unplaced);
    }

    /** How many the held-back groups' cells hold: a bare headcount, never a split. */
    int heldBack() {
        return heldBack;
    }

    /** The executive's group is shown on its own, so nothing broken out of it can reveal a held-back cell. */
    boolean isInGroupShownAlone(ExecutiveRow row) {
        return row.seniority() == null ? unplacedShown : shownAlone.contains(row.seniority());
    }

    /** Everyone a shown figure counts — alone, folded, or with no level — and nobody held back. */
    List<ExecutiveRow> shownRows() {
        List<ExecutiveRow> rows = new ArrayList<>(rowsAt(shownAlone));
        rows.addAll(foldedRows());
        if (unplacedShown) {
            rows.addAll(unplaced);
        }
        return rows;
    }

    long[] cellsOf(List<ExecutiveRow> rows) {
        return cellsOf.apply(rows);
    }

    private List<ExecutiveRow> rowsAt(List<Seniority> levels) {
        return levels.stream().flatMap(level -> at(level).stream()).toList();
    }

    private static long count(List<ExecutiveRow> rows, Predicate<ExecutiveRow> test) {
        return rows.stream().filter(test).count();
    }

    private static int sum(long[] cells) {
        return (int) Arrays.stream(cells).sum();
    }
}
