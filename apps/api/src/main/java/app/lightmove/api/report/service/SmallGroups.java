package app.lightmove.api.report.service;

import java.util.Arrays;
import java.util.List;
import org.springframework.modulith.NamedInterface;

/**
 * The one small-group rule every demographic figure obeys, the report's and the dashboard's alike (#1468): a group in
 * which any cell counts one or two people is too small to show, since a reader who knows who is in it can single them
 * out — two men and one woman name the woman.
 */
@NamedInterface(name = "api", propagate = false)
public final class SmallGroups {

    public static final int SMALLEST_SHOWN = 3;

    private SmallGroups() {
    }

    public static boolean tooSmallToShow(long... cells) {
        return Arrays.stream(cells).anyMatch(count -> count > 0 && count < SMALLEST_SHOWN);
    }

    public static boolean tooSmallToShow(List<? extends Number> cells) {
        return tooSmallToShow(cells.stream().mapToLong(Number::longValue).toArray());
    }
}
