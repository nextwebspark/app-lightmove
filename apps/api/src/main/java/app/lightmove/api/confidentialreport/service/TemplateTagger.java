package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.model.TemplateChoice;
import app.lightmove.api.confidentialreport.model.TemplateLeftover;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Writes the tags onto the file as uploaded, so a change on the review page is the same edit made again from the start.
 * Values first, then the sections around them innermost out, removals last: no edit's place moves before it is made.
 */
final class TemplateTagger {

    private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final int MOST_BETWEEN_OPTIONS = 3;

    private TemplateTagger() {
    }

    static byte[] tag(byte[] original, TemplateMapping read) {
        DocxPackage docx = DocxPackage.read(original);
        DocxOutline outline = DocxOutline.of(docx);
        TemplateRanges ranges = TemplateRanges.of(outline);
        Map<String, String> custom = customTags(read, ranges);
        Set<String> notShown = layoutsAndExamplesGone(read, ranges);
        List<String> leftOut = leftOut(read, notShown);
        Set<String> removed = new HashSet<>(notShown);
        removed.addAll(leftOut);
        List<TemplatePart> parts = read.parts().stream()
                .filter(TemplatePart::fills)
                .filter(part -> !removed.contains(part.paragraph()))
                .toList();
        Set<String> dropped = parts.stream().flatMap(part -> part.drops().stream()).collect(Collectors.toSet());
        Set<String> leaving = new LinkedHashSet<>();
        dropped.stream().filter(drop -> !notShown.contains(drop)).forEach(leaving::add);
        leftOut.stream().filter(paragraph -> !dropped.contains(paragraph)).forEach(leaving::add);
        Set<String> held = new HashSet<>(notShown);
        parts.forEach(part -> held.add(part.paragraph()));
        if (read.rating() != null) {
            held.addAll(ranges.paragraphsOf(read.rating().from(), read.rating().to()));
        }
        TemplateMapping mapping = read.withRepeats(read.repeats().stream()
                .map(repeat -> trimmed(repeat, leaving, held, outline, ranges)).toList());
        Set<String> boundaries = boundariesOf(mapping, ranges, outline);
        for (TemplatePart part : parts) {
            fill(outline, part, tagOf(part, mapping, ranges, custom));
            part.drops().stream().filter(boundaries::contains).forEach(drop -> outline.replace(drop, null, ""));
        }
        leftOut.stream().filter(boundaries::contains).forEach(paragraph -> outline.replace(paragraph, null, ""));
        mapping.parts().stream()
                .filter(part -> part.kind() == TemplatePartKind.REMOVED && part.replace() != null)
                .filter(part -> !removed.contains(part.paragraph()))
                .forEach(part -> outline.replace(part.paragraph(), part.replace(), ""));
        for (TemplatePart part : parts) {
            if (hidesWhenEmpty(part)) {
                wrap(outline, part, tagOf(part, mapping, ranges, custom), mapping, ranges);
            }
        }
        mapping.repeats().stream()
                .sorted(Comparator.comparingInt((TemplateRepeat repeat) -> ranges.paragraphsOf(repeat.from(),
                        repeat.to()).size()))
                .forEach(repeat -> around(outline, ranges, repeat.from(), repeat.to(), tagOfRepeat(repeat, mapping,
                        ranges)));
        if (mapping.rating() != null) {
            rate(outline, ranges, mapping.rating());
        }
        for (TemplateChoice choice : mapping.choices()) {
            for (int option = 0; option < choice.options().size(); option++) {
                if (option != choice.keep()) {
                    outline.removeBlocks(choice.options().get(option).from(), choice.options().get(option).to());
                }
            }
            betweenOptions(choice, ranges).forEach(outline::removeParagraph);
        }
        for (TemplateRepeat repeat : mapping.repeats()) {
            if (repeat.removesExamples() && repeat.overRows()) {
                ranges.rowsBetween(repeat.examplesFrom(), repeat.examplesTo()).forEach(outline::removeRow);
            } else if (repeat.removesExamples()) {
                ranges.paragraphsOf(repeat.examplesFrom(), repeat.examplesTo()).forEach(outline::removeParagraph);
            }
        }
        Set<String> going = new LinkedHashSet<>(leaving);
        going.removeAll(boundaries);
        held.addAll(boundaries);
        removeWithEmptiedRows(outline, going, held);
        outline.finish();
        return docx.write();
    }

    /**
     * Takes the paragraphs out, and a table row with them where they were all it held besides blank lines: what is
     * left of it would print as an empty bordered row.
     */
    private static void removeWithEmptiedRows(DocxOutline outline, Set<String> going, Set<String> held) {
        Set<String> emptied = going.stream()
                .map(paragraph -> outline.paragraph(paragraph).map(OutlineParagraph::row).orElse(null))
                .filter(Objects::nonNull).distinct()
                .filter(row -> !outline.nestsTables(row) && allGo(outline.paragraphsOfRow(row), going, held, outline))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        emptied.forEach(outline::removeRow);
        going.stream().filter(paragraph -> outline.paragraph(paragraph).map(OutlineParagraph::row)
                .filter(emptied::contains).isEmpty()).forEach(outline::removeParagraph);
    }

    /**
     * A repeat less the rows (or lines outside a table) at its edges that the removals empty: its tags would keep them,
     * blank, once per item.
     */
    private static TemplateRepeat trimmed(TemplateRepeat repeat, Set<String> leaving, Set<String> held,
                                          DocxOutline outline, TemplateRanges ranges) {
        List<String> units = repeat.overRows() ? ranges.rowsBetween(repeat.from(), repeat.to())
                : ranges.paragraphsOf(repeat.from(), repeat.to());
        Predicate<String> goes = unit -> repeat.overRows()
                ? !outline.nestsTables(unit) && allGo(outline.paragraphsOfRow(unit), leaving, held, outline)
                : outline.paragraph(unit).filter(paragraph -> paragraph.row() == null).isPresent()
                        && allGo(List.of(unit), leaving, held, outline);
        int first = 0;
        int last = units.size() - 1;
        while (first < last && goes.test(units.get(first))) {
            first++;
        }
        while (last > first && goes.test(units.get(last))) {
            last--;
        }
        return first == 0 && last == units.size() - 1 ? repeat : repeat.startingAt(units.get(first))
                .withUnit(units.get(last), repeat.examplesFrom(), repeat.examplesTo());
    }

    /** Lines a removal takes, blank ones beside them aside, and none a value or a section is written into. */
    private static boolean allGo(List<String> paragraphs, Set<String> going, Set<String> held, DocxOutline outline) {
        return paragraphs.stream().anyMatch(going::contains) && paragraphs.stream()
                .allMatch(id -> !held.contains(id) && (going.contains(id) || outline.paragraph(id)
                        .filter(paragraph -> paragraph.text().isBlank() && !paragraph.picture()).isPresent()));
    }

    /** What stands between a choice's options, the "or" to whoever fills the template in by hand: it never prints. */
    static List<String> betweenOptions(TemplateChoice choice, TemplateRanges ranges) {
        List<String> between = new ArrayList<>();
        for (int option = 1; option < choice.options().size(); option++) {
            List<String> gap = ranges.looseBetween(choice.options().get(option - 1).to(),
                    choice.options().get(option).from());
            if (gap.size() <= MOST_BETWEEN_OPTIONS) {
                between.addAll(gap);
            }
        }
        return between;
    }

    /**
     * Each custom part's tag: {@code custom.reasonForChange} at the top, {@code customReasonForChange} inside a repeat,
     * where it is the item's own; numbered where two parts would share one.
     */
    static Map<String, String> customTags(TemplateMapping mapping, TemplateRanges ranges) {
        Map<String, String> tags = new LinkedHashMap<>();
        Set<String> taken = new HashSet<>();
        mapping.parts().stream().map(TemplatePart::tag).filter(Objects::nonNull).forEach(taken::add);
        for (TemplatePart part : mapping.parts()) {
            if (part.field() != ReportTemplateField.CUSTOM) {
                continue;
            }
            if (part.tag() != null) {
                tags.put(part.id(), part.tag());
                continue;
            }
            boolean inRepeat = mapping.repeats().stream()
                    .anyMatch(repeat -> ranges.contains(repeat.from(), repeat.to(), part.paragraph()));
            String words = camel(part.label() == null || part.label().isBlank() ? part.asks() : part.label());
            String base = inRepeat ? "custom" + Character.toUpperCase(words.charAt(0)) + words.substring(1)
                    : "custom." + words;
            String tag = base;
            for (int n = 2; !taken.add(tag); n++) {
                tag = base + n;
            }
            tags.put(part.id(), tag);
        }
        return tags;
    }

    private static void fill(DocxOutline outline, TemplatePart part, String tag) {
        String paragraph = part.paragraph();
        if (part.kind() == TemplatePartKind.VALUE || part.kind() == TemplatePartKind.NARRATIVE) {
            outline.replace(paragraph, part.replace(), "{{" + tag + "}}");
            outline.unhighlightTags(paragraph);
        } else if (part.kind() == TemplatePartKind.LIST) {
            outline.replace(paragraph, part.replace(), "{{#" + tag + "}}{{.}}{{/" + tag + "}}");
            outline.unhighlightTags(paragraph);
        } else if (part.kind() == TemplatePartKind.IMAGE) {
            outline.append(paragraph, "{{@" + tag + "}}");
        }
    }

    private static boolean hidesWhenEmpty(TemplatePart part) {
        return part.ifEmpty() == TemplateIfEmpty.HIDE
                && (part.kind() == TemplatePartKind.VALUE || part.kind() == TemplatePartKind.NARRATIVE);
    }

    /**
     * Hidden when empty: the table row it is the one value of, or else its own paragraph. A row holding two values is
     * not hidden for one of them.
     */
    private static void wrap(DocxOutline outline, TemplatePart part, String tag, TemplateMapping mapping,
                             TemplateRanges ranges) {
        Optional<String> row = wrappedRowOf(outline, part, mapping, ranges);
        if (row.isPresent()) {
            List<String> inRow = outline.paragraphsOfRow(row.get());
            outline.prepend(inRow.getFirst(), "{{#" + tag + "}}");
            outline.append(inRow.getLast(), "{{/" + tag + "}}");
        } else {
            outline.prepend(part.paragraph(), "{{#" + tag + "}}");
            outline.append(part.paragraph(), "{{/" + tag + "}}");
        }
    }

    /** The table row a part hidden when empty takes with it: one where it is the only value, outside the rating. */
    private static Optional<String> wrappedRowOf(DocxOutline outline, TemplatePart part, TemplateMapping mapping,
                                                 TemplateRanges ranges) {
        String row = outline.paragraph(part.paragraph()).map(OutlineParagraph::row).orElse(null);
        if (row == null) {
            return Optional.empty();
        }
        boolean onlyValueOfRow = mapping.parts().stream()
                .filter(TemplatePart::fills)
                .filter(other -> outline.paragraph(other.paragraph()).map(OutlineParagraph::row)
                        .filter(row::equals).isPresent())
                .count() == 1;
        boolean ratingRow = mapping.rating() != null
                && ranges.rowsBetween(mapping.rating().from(), mapping.rating().to()).contains(row);
        return onlyValueOfRow && !ratingRow ? Optional.of(row) : Optional.empty();
    }

    private static void around(DocxOutline outline, TemplateRanges ranges, String from, String to, String tag) {
        List<String> inRun = ranges.paragraphsOf(from, to);
        outline.prepend(inRun.getFirst(), "{{#" + tag + "}}");
        outline.append(inRun.getLast(), "{{/" + tag + "}}");
    }

    /**
     * Example rows: the first becomes the competency row repeated per competency, the rest go. A fixed framework's
     * rows stay, each its own {@code ratings.rN}.
     */
    private static void rate(DocxOutline outline, TemplateRanges ranges, TemplateRating rating) {
        List<String> rows = ranges.rowsBetween(rating.from(), rating.to());
        if (rows.isEmpty()) {
            return;
        }
        if (rating.examples()) {
            String first = rows.getFirst();
            nameOf(outline, first, rating);
            levelOf(outline, first, rating, "");
            around(outline, ranges, first, first, ReportTemplateField.COMPETENCIES.value());
            rows.subList(1, rows.size()).forEach(outline::removeRow);
            return;
        }
        for (int row = 0; row < rows.size(); row++) {
            levelOf(outline, rows.get(row), rating, "ratings.r" + (row + 1) + ".");
        }
    }

    private static void nameOf(DocxOutline outline, String row, TemplateRating rating) {
        firstOfCell(outline, row, rating.nameCell())
                .ifPresent(paragraph -> outline.replace(paragraph, null,
                        "{{" + ReportTemplateField.COMPETENCY_NAME.tag() + "}}"));
    }

    private static void levelOf(DocxOutline outline, String row, TemplateRating rating, String prefix) {
        if (rating.levelCells().isEmpty()) {
            return;
        }
        int cell = rating.levelCells().getFirst();
        switch (rating.style()) {
            case COLUMN_MARK -> markColumns(outline, row, rating, prefix);
            case BAR -> outline.paragraphsOfRow(row).stream()
                    .filter(id -> outline.paragraph(id).filter(paragraph -> paragraph.cell() == cell
                            && paragraph.picture()).isPresent())
                    .findFirst()
                    .ifPresent(paragraph -> outline.append(paragraph, "{{@" + prefix + "levelBar}}"));
            case WORD -> firstOfCell(outline, row, cell)
                    .ifPresent(paragraph -> outline.replace(paragraph, null, "{{" + prefix + "level}}"));
            case SYMBOLS -> firstOfCell(outline, row, cell)
                    .ifPresent(paragraph -> outline.replace(paragraph, null, "{{" + prefix + "levelSymbols}}"));
        }
    }

    private static void markColumns(DocxOutline outline, String row, TemplateRating rating, String prefix) {
        String mark = rating.mark() == null || rating.mark().isBlank() ? "●" : rating.mark();
        for (int level = 0; level < rating.levelCells().size(); level++) {
            String flag = prefix + "levelIs" + (level + 1);
            firstOfCell(outline, row, rating.levelCells().get(level)).ifPresent(paragraph ->
                    outline.replace(paragraph, null, "{{#" + flag + "}}" + mark + "{{/" + flag + "}}"));
        }
    }

    private static Optional<String> firstOfCell(DocxOutline outline, String row, int cell) {
        return outline.paragraphsOfRow(row).stream()
                .filter(id -> outline.paragraph(id).map(OutlineParagraph::cell).filter(found -> found == cell)
                        .isPresent())
                .findFirst();
    }

    /** A field's tag where the part is: its last name inside the repeat it belongs to, its key elsewhere. */
    static String tagOf(TemplatePart part, TemplateMapping mapping, TemplateRanges ranges,
                        Map<String, String> custom) {
        if (part.field() == ReportTemplateField.CUSTOM) {
            return custom.get(part.id());
        }
        ReportTemplateField field = part.field();
        boolean inItsRepeat = field.repeat() != null && mapping.repeats().stream()
                .anyMatch(repeat -> repeat.field() == field.repeat()
                        && ranges.contains(repeat.from(), repeat.to(), part.paragraph()));
        return inItsRepeat ? field.tag() : field.value();
    }

    private static String tagOfRepeat(TemplateRepeat repeat, TemplateMapping mapping, TemplateRanges ranges) {
        ReportTemplateField parent = repeat.field().repeat();
        boolean inParent = parent != null && mapping.repeats().stream()
                .anyMatch(outer -> outer.field() == parent && outer != repeat
                        && ranges.within(repeat.from(), repeat.to(), outer.from(), outer.to()));
        return inParent ? repeat.field().tag() : repeat.field().value();
    }

    /**
     * The paragraphs a section's tags are written into: the first and last of each repeat, of the rating's rows and of
     * a row a part hidden when empty wraps. A drop there loses its text and keeps its place, or the tag would go too.
     */
    private static Set<String> boundariesOf(TemplateMapping mapping, TemplateRanges ranges, DocxOutline outline) {
        Set<String> boundaries = new HashSet<>();
        mapping.parts().stream().filter(TemplatePart::fills).filter(TemplateTagger::hidesWhenEmpty)
                .forEach(part -> wrappedRowOf(outline, part, mapping, ranges).ifPresent(row -> {
                    List<String> inRow = outline.paragraphsOfRow(row);
                    boundaries.add(inRow.getFirst());
                    boundaries.add(inRow.getLast());
                }));
        mapping.repeats().forEach(repeat -> {
            List<String> run = ranges.paragraphsOf(repeat.from(), repeat.to());
            if (!run.isEmpty()) {
                boundaries.add(run.getFirst());
                boundaries.add(run.getLast());
            }
        });
        if (mapping.rating() != null) {
            boundaries.addAll(ranges.paragraphsOf(mapping.rating().from(), mapping.rating().from()));
        }
        return boundaries;
    }

    /** What no report shows: the layouts not kept, the repeats' examples, and what the admin left out. */
    static Set<String> removedParagraphs(TemplateMapping mapping, TemplateRanges ranges) {
        Set<String> removed = layoutsAndExamplesGone(mapping, ranges);
        removed.addAll(leftOut(mapping, removed));
        return removed;
    }

    private static Set<String> layoutsAndExamplesGone(TemplateMapping mapping, TemplateRanges ranges) {
        Set<String> removed = new HashSet<>();
        for (TemplateChoice choice : mapping.choices()) {
            for (int option = 0; option < choice.options().size(); option++) {
                if (option != choice.keep()) {
                    removed.addAll(ranges.paragraphsOf(choice.options().get(option).from(),
                            choice.options().get(option).to()));
                }
            }
            removed.addAll(betweenOptions(choice, ranges));
        }
        mapping.repeats().stream().filter(TemplateRepeat::removesExamples)
                .forEach(repeat -> removed.addAll(ranges.paragraphsOf(repeat.examplesFrom(), repeat.examplesTo())));
        return removed;
    }

    /**
     * The paragraphs the admin left out that nothing else takes: a part left out whole and its drops, and text kept
     * from the template that they removed.
     */
    private static List<String> leftOut(TemplateMapping mapping, Set<String> removedAlready) {
        Set<String> leftOut = new LinkedHashSet<>();
        for (TemplatePart part : mapping.parts()) {
            if (part.kind() == TemplatePartKind.REMOVED) {
                if (part.replace() == null) {
                    leftOut.add(part.paragraph());
                }
                leftOut.addAll(part.drops());
            }
        }
        mapping.leftovers().stream().filter(TemplateLeftover::removed).map(TemplateLeftover::paragraph)
                .forEach(leftOut::add);
        leftOut.removeAll(removedAlready);
        return List.copyOf(leftOut);
    }

    /** "Reason for the change" → {@code reasonForTheChange}. */
    static String camel(@Nullable String words) {
        List<String> parts = new ArrayList<>();
        for (String word : NOT_A_WORD.split(words == null ? "" : words.strip())) {
            if (!word.isEmpty()) {
                parts.add(word.toLowerCase(Locale.ROOT));
            }
        }
        if (parts.isEmpty()) {
            return "part";
        }
        StringBuilder camel = new StringBuilder(parts.getFirst());
        for (String word : parts.subList(1, Math.min(parts.size(), 6))) {
            camel.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        String ascii = camel.toString().replaceAll("[^A-Za-z0-9]", "");
        return ascii.isEmpty() || !Character.isLetter(ascii.charAt(0)) ? "part" + ascii : ascii;
    }
}
