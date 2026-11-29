package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.service.DocxOutline;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * A run of an outline, first and last inclusive: table rows of one table ({@code d.t2.r3}–{@code d.t2.r8}), or
 * paragraphs ({@code d.p20}–{@code d.p26}) of one part, in reading order.
 */
record TemplateRanges(DocxOutline outline) {

    private static final Pattern ROW = Pattern.compile("(.+\\.t\\d+)\\.r(\\d+)");

    /** Whether {@code from}–{@code to} names a run this outline holds, in order. */
    boolean isRun(String from, String to) {
        Optional<int[]> rows = rowsOf(from, to);
        if (rows.isPresent()) {
            return outline.hasRow(from) && outline.hasRow(to) && rows.get()[0] <= rows.get()[1];
        }
        int first = outline.positionOf(from);
        int last = outline.positionOf(to);
        return first >= 0 && last >= first && partOf(from).equals(partOf(to));
    }

    boolean contains(String from, String to, String paragraphId) {
        Optional<int[]> rows = rowsOf(from, to);
        if (rows.isPresent()) {
            OutlineParagraph paragraph = outline.paragraph(paragraphId).orElse(null);
            String row = paragraph == null ? null : paragraph.row();
            Matcher in = row == null ? null : ROW.matcher(row);
            if (in == null || !in.matches() || !in.group(1).equals(tableOf(from))) {
                return false;
            }
            int number = Integer.parseInt(in.group(2));
            return number >= rows.get()[0] && number <= rows.get()[1];
        }
        int position = outline.positionOf(paragraphId);
        return position >= outline.positionOf(from) && position <= outline.positionOf(to);
    }

    /** Whether {@code inner} lies wholly inside {@code outer}. */
    boolean within(String innerFrom, String innerTo, String outerFrom, String outerTo) {
        List<String> inner = paragraphsOf(innerFrom, innerTo);
        return !inner.isEmpty() && inner.stream().allMatch(id -> contains(outerFrom, outerTo, id));
    }

    List<String> paragraphsOf(String from, String to) {
        return outline.paragraphs().stream().map(OutlineParagraph::id).filter(id -> contains(from, to, id)).toList();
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
}
