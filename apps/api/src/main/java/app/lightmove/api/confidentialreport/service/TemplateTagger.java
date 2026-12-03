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
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Writes the tags onto the file as uploaded, so a change on the review page is the same edit made again from the start.
 * Values first, then the sections around them innermost out, removals last: no edit's place moves before it is made.
 */
final class TemplateTagger {

    private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

    private TemplateTagger() {
    }

    static byte[] tag(byte[] original, TemplateMapping mapping) {
        DocxPackage docx = DocxPackage.read(original);
        DocxOutline outline = DocxOutline.of(docx);
        TemplateRanges ranges = TemplateRanges.of(outline);
        Map<String, String> custom = customTags(mapping, ranges);
        Set<String> notShown = layoutsAndExamplesGone(mapping, ranges);
        List<String> leftOut = leftOut(mapping, notShown);
        Set<String> removed = new HashSet<>(notShown);
        removed.addAll(leftOut);
        List<TemplatePart> parts = mapping.parts().stream()
                .filter(TemplatePart::fills)
                .filter(part -> !removed.contains(part.paragraph()))
                .toList();
        Set<String> boundaries = boundariesOf(mapping, ranges);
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
        for (TemplatePart part : parts) {
            part.drops().stream().filter(drop -> !boundaries.contains(drop)).forEach(outline::removeParagraph);
        }
        for (TemplateChoice choice : mapping.choices()) {
            for (int option = 0; option < choice.options().size(); option++) {
                if (option != choice.keep()) {
                    outline.removeBlocks(choice.options().get(option).from(), choice.options().get(option).to());
                }
            }
        }
        for (TemplateRepeat repeat : mapping.repeats()) {
            if (repeat.removesExamples() && repeat.overRows()) {
                ranges.rowsBetween(repeat.examplesFrom(), repeat.examplesTo()).forEach(outline::removeRow);
            } else if (repeat.removesExamples()) {
                ranges.paragraphsOf(repeat.examplesFrom(), repeat.examplesTo()).forEach(outline::removeParagraph);
            }
        }
        Set<String> dropped = parts.stream().flatMap(part -> part.drops().stream()).collect(Collectors.toSet());
        leftOut.stream().filter(paragraph -> !boundaries.contains(paragraph) && !dropped.contains(paragraph))
                .forEach(outline::removeParagraph);
        outline.finish();
        return docx.write();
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
        } else if (part.kind() == TemplatePartKind.LIST) {
            outline.replace(paragraph, part.replace(), "{{#" + tag + "}}{{.}}{{/" + tag + "}}");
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
        OutlineParagraph paragraph = outline.paragraph(part.paragraph()).orElseThrow();
        String row = paragraph.row();
        boolean onlyValueOfRow = row != null && mapping.parts().stream()
                .filter(TemplatePart::fills)
                .filter(other -> outline.paragraph(other.paragraph()).map(OutlineParagraph::row)
                        .filter(row::equals).isPresent())
                .count() == 1;
        boolean ratingRow = row != null && mapping.rating() != null
                && ranges.rowsBetween(mapping.rating().from(), mapping.rating().to()).contains(row);
        if (onlyValueOfRow && !ratingRow) {
            List<String> inRow = outline.paragraphsOfRow(row);
            outline.prepend(inRow.getFirst(), "{{#" + tag + "}}");
            outline.append(inRow.getLast(), "{{/" + tag + "}}");
        } else {
            outline.prepend(part.paragraph(), "{{#" + tag + "}}");
            outline.append(part.paragraph(), "{{/" + tag + "}}");
        }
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
     * The first and last paragraphs of each repeat and of the rating's rows: they carry its tags, so a drop there loses
     * its text and keeps its place.
     */
    private static Set<String> boundariesOf(TemplateMapping mapping, TemplateRanges ranges) {
        Set<String> boundaries = new HashSet<>();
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
