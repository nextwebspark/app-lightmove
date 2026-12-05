package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.RatingStyle;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * An uploaded template's competency rating: its rows ({@code from} to {@code to}) and what each names ({@code
 * rowNames}), where and how a level is drawn, the levels lowest first, and the score out of 10 each level from the
 * second starts at ({@code bands}). Example rows give way to the position's competencies; a framework's rows stay.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateRating(String from, String to, int nameCell, List<Integer> levelCells, RatingStyle style,
                             @Nullable String mark, List<String> levels, List<BigDecimal> bands, boolean examples,
                             List<String> rowNames, boolean sure, boolean confirmed) {

    public TemplateRating {
        levelCells = levelCells == null ? List.of() : List.copyOf(levelCells);
        levels = levels == null ? List.of() : List.copyOf(levels);
        bands = bands == null ? List.of() : List.copyOf(bands);
        rowNames = rowNames == null ? List.of() : List.copyOf(rowNames);
    }

    /** Equal bands over 0–10: with five levels, 2, 4, 6 and 8. */
    public static List<BigDecimal> equalBands(int levels) {
        return IntStream.range(1, Math.max(levels, 1))
                .mapToObj(step -> BigDecimal.TEN.multiply(BigDecimal.valueOf(step))
                        .divide(BigDecimal.valueOf(levels), 1, RoundingMode.HALF_UP))
                .toList();
    }

    public TemplateRating confirmedWith(List<String> newLevels, List<BigDecimal> newBands, boolean newExamples) {
        return new TemplateRating(from, to, nameCell, levelCells, style, mark, newLevels, newBands, newExamples,
                rowNames, sure, true);
    }
}
