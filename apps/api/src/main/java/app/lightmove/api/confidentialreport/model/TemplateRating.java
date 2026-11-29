package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.RatingStyle;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * An uploaded template's competency rating, read once: the table rows of its competencies ({@code from} to {@code to}),
 * the cell naming each, how a level is drawn and where ({@code levelCells}: one cell for a bar, a word or symbols; one
 * per level for a mark in its column, with the {@code mark} the template draws), the levels from lowest to highest, and
 * the scores out of 10 each level from the second starts at ({@code bands}). Example rows are replaced by the
 * position's competencies; a fixed framework's rows stay and are named in {@code fixedRows}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateRating(String from, String to, int nameCell, List<Integer> levelCells, RatingStyle style,
                             @Nullable String mark, List<String> levels, List<BigDecimal> bands, boolean examples,
                             List<String> fixedRows, boolean sure, boolean confirmed) {

    public TemplateRating {
        levelCells = levelCells == null ? List.of() : List.copyOf(levelCells);
        levels = levels == null ? List.of() : List.copyOf(levels);
        bands = bands == null ? List.of() : List.copyOf(bands);
        fixedRows = fixedRows == null ? List.of() : List.copyOf(fixedRows);
    }

    /** Equal bands over 0–10: with five levels, 2, 4, 6 and 8. */
    public static List<BigDecimal> equalBands(int levels) {
        return IntStream.range(1, Math.max(levels, 1))
                .mapToObj(step -> BigDecimal.TEN.multiply(BigDecimal.valueOf(step))
                        .divide(BigDecimal.valueOf(levels), 1, RoundingMode.HALF_UP))
                .toList();
    }

    public TemplateRating confirmedWith(List<BigDecimal> newBands, boolean newExamples) {
        return new TemplateRating(from, to, nameCell, levelCells, style, mark, levels, newBands, newExamples,
                fixedRows, sure, true);
    }
}
