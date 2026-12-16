package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.TemplateOutline;
import app.lightmove.api.core.docx.service.DocxOutline;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * A run of an outline, first and last inclusive: table rows of one table ({@code d.t2.r3}–{@code d.t2.r8}), or
 * paragraphs ({@code d.p20}–{@code d.p26}) of one part, in reading order. It works from the kept outline alone, so the
 * review page answers what a part sits in without opening the file.
 */
final class TemplateRanges {

    private static final Pattern ROW = Pattern.compile("(.+\\.t\\d+)\\.r(\\d+)");

    private final TemplateOutline outline;
    private final Map<String, Integer> positions = new HashMap<>();

    TemplateRanges(TemplateOutline outline) {
        this.outline = outline;
        for (int at = 0; at < outline.paragraphs().size(); at++) {
            positions.put(outline.paragraphs().get(at), at);
        }
    }

    static TemplateRanges of(DocxOutline outline) {
        return new TemplateRanges(TemplateOutline.of(outline.paragraphs()));
    }

    /** Whether {@code from}–{@code to} names a run this outline holds, in order. */
    boolean isRun(String from, String to) {
        Optional<int[]> rows = rowsOf(from, to);
        if (rows.isPresent()) {
            return outline.rowStarts().containsKey(from) && outline.rowStarts().containsKey(to)
                    && rows.get()[0] <= rows.get()[1];
        }
        int first = positionOf(from);
        int last = positionOf(to);
        return first >= 0 && last >= first && partOf(from).equals(partOf(to));
    }

    boolean contains(String from, String to, String paragraphId) {
        Optional<int[]> rows = rowsOf(from, to);
        if (rows.isPresent()) {
            String row = outline.rowOf().get(paragraphId);
            Matcher in = row == null ? null : ROW.matcher(row);
            if (in == null || !in.matches() || !in.group(1).equals(tableOf(from))) {
                return false;
            }
            int number = Integer.parseInt(in.group(2));
            return number >= rows.get()[0] && number <= rows.get()[1];
        }
        int position = positionOf(paragraphId);
        return position >= 0 && position >= positionOf(from) && position <= positionOf(to);
    }

    /** Whether {@code inner} lies wholly inside {@code outer}. */
    boolean within(String innerFrom, String innerTo, String outerFrom, String outerTo) {
        List<String> inner = paragraphsOf(innerFrom, innerTo);
        return !inner.isEmpty() && inner.stream().allMatch(id -> contains(outerFrom, outerTo, id));
    }

    List<String> paragraphsOf(String from, String to) {
        return outline.paragraphs().stream().filter(id -> contains(from, to, id)).toList();
    }

    /** What comes right after {@code id}: the next row of its table, or the next paragraph of its part. */
    Optional<String> after(String id) {
        Matcher row = ROW.matcher(id);
        if (row.matches()) {
            String next = row.group(1) + ".r" + (Integer.parseInt(row.group(2)) + 1);
            return outline.rowStarts().containsKey(next) ? Optional.of(next) : Optional.empty();
        }
        int position = positionOf(id);
        if (position < 0 || position + 1 >= outline.paragraphs().size()) {
            return Optional.empty();
        }
        String next = outline.paragraphs().get(position + 1);
        return partOf(next).equals(partOf(id)) ? Optional.of(next) : Optional.empty();
    }

    /** The paragraphs of one part strictly between two, outside any table: empty where a table row is among them. */
    List<String> looseBetween(String after, String before) {
        int first = positionOf(after);
        int last = positionOf(before);
        if (first < 0 || last <= first + 1 || !partOf(after).equals(partOf(before))) {
            return List.of();
        }
        List<String> between = outline.paragraphs().subList(first + 1, last);
        return between.stream().anyMatch(outline.rowOf()::containsKey) ? List.of() : List.copyOf(between);
    }

    /** The rows {@code from}–{@code to} name, in order. */
    List<String> rowsBetween(String from, String to) {
        Optional<int[]> rows = rowsOf(from, to);
        if (rows.isEmpty()) {
            return List.of();
        }
        String table = tableOf(from);
        return IntStream.rangeClosed(rows.get()[0], rows.get()[1])
                .mapToObj(number -> table + ".r" + number).toList();
    }

    private static Optional<int[]> rowsOf(String from, String to) {
        Matcher first = ROW.matcher(from);
        Matcher last = ROW.matcher(to);
        if (!first.matches() || !last.matches() || !first.group(1).equals(last.group(1))) {
            return Optional.empty();
        }
        return Optional.of(new int[] {Integer.parseInt(first.group(2)), Integer.parseInt(last.group(2))});
    }

    private static @Nullable String tableOf(String row) {
        Matcher matcher = ROW.matcher(row);
        return matcher.matches() ? matcher.group(1) : null;
    }

    private static String partOf(String paragraphId) {
        return paragraphId.substring(0, paragraphId.indexOf('.'));
    }

    private int positionOf(String paragraphId) {
        return positions.getOrDefault(paragraphId, -1);
    }
}
