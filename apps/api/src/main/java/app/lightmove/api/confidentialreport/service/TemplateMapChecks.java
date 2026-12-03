package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.withoutNulls;
import static app.lightmove.api.core.text.service.SuppliedText.blankToNull;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.RatingStyle;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateFieldShape;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.model.TemplateChoice;
import app.lightmove.api.confidentialreport.model.TemplateChoiceOption;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.confidentialreport.model.TemplateSection;
import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.model.OutlineRow;
import app.lightmove.api.core.docx.service.DocxOutline;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The model's reading of a template held to the template: what does not hold is dropped, or kept and flagged for the
 * admin. A part asking for a person's age, family, nationality or gender is only ever filled from its field. A repeat
 * is one item's block; the template's further examples of it are named so they can go.
 */
final class TemplateMapChecks {

    static final int LONGEST_LABEL = 80;
    static final int LONGEST_INSTRUCTION = 500;
    static final int LONGEST_ASKS = 120;
    static final int LONGEST_SECTION = 60;
    private static final int MOST_LEVELS = 10;
    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2,3}");
    private static final List<Map.Entry<Pattern, ReportTemplateField>> SENSITIVE_ASKS = List.of(
            Map.entry(Pattern.compile("(?iU)\\b(born|birth|birthday|age|aged|ages|year of birth|date of birth|wiek"
                    + "|urodz\\w*)\\b"), ReportTemplateField.CANDIDATE_AGE),
            Map.entry(Pattern.compile("(?iU)\\b(marital|married|spouse|partner's|children|family status|stan cywilny)"
                    + "\\b"), ReportTemplateField.CANDIDATE_MARITAL_STATUS),
            Map.entry(Pattern.compile("(?iU)\\b(nationality|nationalities|citizenship|narodowo\\w*|obywatel\\w*)\\b"),
                    ReportTemplateField.CANDIDATE_NATIONALITY),
            Map.entry(Pattern.compile("(?iU)\\b(gender|sex|płeć)\\b"), ReportTemplateField.CANDIDATE_GENDER));
    private static final Pattern NEVER_FILLED = Pattern.compile(
            "(?iU)\\b(religion|religious|faith|health|medical|disability|disabilities|disabled|ethnicity|ethnic|race"
                    + "|wyznanie)\\b");
    private static final int LONGEST_ROW_LABEL = 80;
    /** A role's field where the template repeats employers with no roles inside: the employer's own. */
    private static final Map<ReportTemplateField, ReportTemplateField> EMPLOYER_LEVEL = Map.of(
            ReportTemplateField.ROLE_TITLE, ReportTemplateField.EMPLOYER_TITLE,
            ReportTemplateField.ROLE_DATES, ReportTemplateField.EMPLOYER_SPAN);

    private final DocxOutline outline;
    private final TemplateRanges ranges;
    private final Map<String, Integer> dropped = new LinkedHashMap<>();

    TemplateMapChecks(DocxOutline outline) {
        this.outline = outline;
        this.ranges = TemplateRanges.of(outline);
    }

    TemplateMapping checked(ModelAnswer answer) {
        List<TemplateRepeat> repeats = repeatsOf(answer.repeats());
        List<TemplateChoice> choices = choicesOf(answer.choices());
        TemplateRating rating = ratingOf(answer.rating());
        List<TemplateSection> sections = sectionsOf(answer.sections());
        Set<String> headings = sections.stream().map(TemplateSection::from).collect(Collectors.toSet());
        List<TemplatePart> parts = partsOf(inReadingOrder(answer), repeats, headings);
        List<TemplateRepeat> held = heldTo(repeats, parts, choices, rating);
        String language = Optional.ofNullable(blankToNull(answer.language())).map(code -> code.toLowerCase(Locale.ROOT))
                .filter(code -> LANGUAGE.matcher(code).matches()).orElse("en");
        return new TemplateMapping(language, sections, withoutExamples(parts, held), held, choices, rating, false,
                false);
    }

    /** What the model gave that did not hold and was dropped, by kind: counted for the log, never its text. */
    Map<String, Integer> dropped() {
        return Map.copyOf(dropped);
    }

    private void drop(String what) {
        dropped.merge(what, 1, Integer::sum);
    }

    /** Every part the reading gave, its repeats' own among them, in the template's order. */
    private List<ModelPart> inReadingOrder(ModelAnswer answer) {
        List<ModelPart> parts = new ArrayList<>(withoutNulls(answer.parts()));
        withoutNulls(answer.repeats()).forEach(repeat -> parts.addAll(withoutNulls(repeat.parts())));
        parts.sort(Comparator.comparingInt(this::readingPositionOf));
        return parts;
    }

    private int readingPositionOf(ModelPart part) {
        int position = part.paragraph() == null ? -1 : outline.positionOf(part.paragraph());
        return position < 0 ? Integer.MAX_VALUE : position;
    }

    private List<TemplateSection> sectionsOf(List<ModelSection> sections) {
        Set<String> starts = new HashSet<>();
        return withoutNulls(sections).stream()
                .filter(section -> blankToNull(section.title()) != null && section.from() != null)
                .filter(section -> outline.positionOf(section.from()) >= 0 && starts.add(section.from()))
                .map(section -> new TemplateSection(cut(section.title(), LONGEST_SECTION), section.from()))
                .sorted((a, b) -> Integer.compare(outline.positionOf(a.from()), outline.positionOf(b.from())))
                .toList();
    }

    private List<TemplateRepeat> repeatsOf(List<ModelRepeat> answered) {
        List<TemplateRepeat> repeats = new ArrayList<>();
        List<ModelRepeat> outerFirst = withoutNulls(answered).stream()
                .sorted(Comparator.comparingInt(repeat -> fieldOf(repeat.field()).map(TemplateMapChecks::depthOf)
                        .orElse(0)))
                .toList();
        for (ModelRepeat answeredRepeat : outerFirst) {
            ModelRepeat repeat = inRows(answeredRepeat);
            ReportTemplateField field = fieldOf(repeat.field())
                    .filter(found -> found.shape() == TemplateFieldShape.REPEAT).orElse(null);
            if (field == null || repeat.from() == null || repeat.to() == null
                    || !ranges.isRun(repeat.from(), repeat.to())) {
                drop("repeats");
                continue;
            }
            boolean placed = field.repeat() == null || repeats.stream()
                    .anyMatch(outer -> outer.field() == field.repeat()
                            && ranges.within(repeat.from(), repeat.to(), outer.from(), outer.to()));
            boolean crosses = repeats.stream().anyMatch(other -> overlaps(other.from(), other.to(), repeat.from(),
                    repeat.to()) && !ranges.within(repeat.from(), repeat.to(), other.from(), other.to())
                    && !ranges.within(other.from(), other.to(), repeat.from(), repeat.to()));
            if (!placed || crosses || repeats.stream().anyMatch(other -> other.field() == field)) {
                drop("repeats");
                continue;
            }
            boolean sure = Boolean.TRUE.equals(repeat.sure());
            String examplesFrom = null;
            String examplesTo = null;
            if (blankToNull(repeat.examplesTo()) != null) {
                examplesFrom = ranges.after(repeat.to()).orElse(null);
                examplesTo = rowOf(repeat.examplesTo().strip(), repeat.from());
                if (examplesFrom == null || !ranges.isRun(examplesFrom, examplesTo)
                        || repeat.from().contains(".r") != examplesTo.contains(".r")) {
                    drop("examples");
                    examplesFrom = null;
                    examplesTo = null;
                    sure = false;
                }
            }
            repeats.add(new TemplateRepeat("repeat-" + (repeats.size() + 1), field, repeat.from(), repeat.to(), sure,
                    examplesFrom, examplesTo, false, false));
        }
        return repeats;
    }

    /**
     * A repeat named by paragraphs that run across a table's cells or rows is those rows: tagged as paragraphs, its
     * tags would open in one cell and close in another, and the template could not be drawn.
     */
    private ModelRepeat inRows(ModelRepeat repeat) {
        if (repeat.from() == null || repeat.to() == null || repeat.from().contains(".r")
                || repeat.to().contains(".r")) {
            return repeat;
        }
        Optional<OutlineParagraph> first = outline.paragraph(repeat.from());
        Optional<OutlineParagraph> last = outline.paragraph(repeat.to());
        if (first.isEmpty() || last.isEmpty() || first.get().row() == null || last.get().row() == null
                || !tableOf(first.get().row()).equals(tableOf(last.get().row()))
                || (first.get().row().equals(last.get().row()) && first.get().cell() == last.get().cell())) {
            return repeat;
        }
        return new ModelRepeat(repeat.field(), first.get().row(), last.get().row(), repeat.examplesTo(), repeat.sure(),
                repeat.parts());
    }

    private static String tableOf(String row) {
        return row.substring(0, row.lastIndexOf(".r"));
    }

    /** The row a paragraph sits in, where a repeat over rows names its examples' last paragraph rather than row. */
    private String rowOf(String examplesTo, String repeatFrom) {
        if (!repeatFrom.contains(".r") || examplesTo.contains(".r")) {
            return examplesTo;
        }
        return outline.paragraph(examplesTo).map(OutlineParagraph::row).orElse(examplesTo);
    }

    private static int depthOf(ReportTemplateField field) {
        int depth = 0;
        for (ReportTemplateField parent = field.repeat(); parent != null; parent = parent.repeat()) {
            depth++;
        }
        return depth;
    }

    /**
     * Each repeat held to the parts read: rows after the last one anything fills, each shaped as a row of the item
     * before them, are further examples (the reading took several examples for one item); examples holding anything
     * filled, another repeat, the rating or a layout choice are not; a repeat nothing inside fills waits for the admin.
     */
    private List<TemplateRepeat> heldTo(List<TemplateRepeat> repeats, List<TemplatePart> parts,
                                        List<TemplateChoice> choices, @Nullable TemplateRating rating) {
        List<TemplateRepeat> held = new ArrayList<>();
        for (TemplateRepeat repeat : repeats) {
            TemplateRepeat checked = oneItem(withoutLeadingHeading(repeat, parts, repeats), parts, repeats);
            if (checked.hasExamples() && !examplesClear(checked, parts, repeats, choices, rating)) {
                drop("examples");
                checked = checked.withUnit(checked.to(), null, null).flagged();
            }
            TemplateRepeat item = checked;
            boolean filled = parts.stream().filter(TemplatePart::fills)
                    .anyMatch(part -> ranges.contains(item.from(), item.to(), part.paragraph()));
            held.add(filled ? checked : checked.flagged());
        }
        return held;
    }

    /**
     * Rows at a repeat's start narrower than its widest, holding nothing filled, are the section's heading: repeated,
     * it would print once per item. The repeat starts after them, for the admin to check.
     */
    private TemplateRepeat withoutLeadingHeading(TemplateRepeat repeat, List<TemplatePart> parts,
                                                 List<TemplateRepeat> repeats) {
        if (!repeat.overRows()) {
            return repeat;
        }
        List<String> rows = ranges.rowsBetween(repeat.from(), repeat.to());
        int widest = rows.stream().mapToInt(this::cellsOf).max().orElse(0);
        int start = 0;
        while (start < rows.size() - 1 && cellsOf(rows.get(start)) < widest
                && !used(rows.get(start), repeat, parts, repeats)) {
            start++;
        }
        return start == 0 ? repeat : repeat.startingAt(rows.get(start)).flagged();
    }

    private int cellsOf(String row) {
        return outline.rows().stream().filter(each -> each.id().equals(row)).mapToInt(OutlineRow::cells).findFirst()
                .orElse(0);
    }

    private TemplateRepeat oneItem(TemplateRepeat repeat, List<TemplatePart> parts, List<TemplateRepeat> repeats) {
        if (!repeat.overRows()) {
            return repeat;
        }
        List<String> rows = ranges.rowsBetween(repeat.from(), repeat.to());
        int lastUsed = -1;
        for (int at = 0; at < rows.size(); at++) {
            if (used(rows.get(at), repeat, parts, repeats)) {
                lastUsed = at;
            }
        }
        if (lastUsed < 0 || lastUsed == rows.size() - 1) {
            return repeat;
        }
        List<String> item = rows.subList(0, lastUsed + 1);
        List<String> rest = rows.subList(lastUsed + 1, rows.size());
        if (rest.size() % item.size() != 0) {
            return repeat;
        }
        for (int at = 0; at < rest.size(); at++) {
            if (!shapeOf(rest.get(at)).equals(shapeOf(item.get(at % item.size())))) {
                return repeat;
            }
        }
        return repeat.withUnit(item.getLast(), rest.getFirst(),
                repeat.hasExamples() ? repeat.examplesTo() : rows.getLast()).flagged();
    }

    private boolean used(String row, TemplateRepeat repeat, List<TemplatePart> parts, List<TemplateRepeat> repeats) {
        List<String> paragraphs = outline.paragraphsOfRow(row);
        return parts.stream().filter(TemplatePart::fills).anyMatch(part -> paragraphs.contains(part.paragraph()))
                || repeats.stream().filter(other -> other != repeat)
                .filter(inner -> ranges.within(inner.from(), inner.to(), repeat.from(), repeat.to()))
                .anyMatch(inner -> paragraphs.stream()
                        .anyMatch(paragraph -> ranges.contains(inner.from(), inner.to(), paragraph)));
    }

    /** Each cell of a row as its lines are drawn: written or blank, bullet or not, and their style. */
    private List<String> shapeOf(String row) {
        Map<Integer, String> cells = new TreeMap<>();
        outline.paragraphsOfRow(row).stream().map(outline::paragraph).flatMap(Optional::stream)
                .forEach(paragraph -> cells.merge(paragraph.cell(), (paragraph.text().isBlank() ? "_" : "t")
                        + (paragraph.listItem() ? "•" : "") + Objects.toString(paragraph.style(), "") + ";",
                        String::concat));
        return List.copyOf(cells.values());
    }

    private boolean examplesClear(TemplateRepeat repeat, List<TemplatePart> parts, List<TemplateRepeat> repeats,
                                  List<TemplateChoice> choices, @Nullable TemplateRating rating) {
        Set<String> examples = new HashSet<>(ranges.paragraphsOf(repeat.examplesFrom(), repeat.examplesTo()));
        boolean filled = parts.stream().filter(TemplatePart::fills).anyMatch(part -> examples.contains(part.paragraph()));
        boolean repeated = repeats.stream().filter(other -> other.field() != repeat.field())
                .anyMatch(other -> {
                    List<String> theirs = ranges.paragraphsOf(other.from(), other.to());
                    boolean around = ranges.within(repeat.from(), repeat.to(), other.from(), other.to());
                    boolean edge = ranges.paragraphsOf(other.from(), other.from()).stream().anyMatch(examples::contains)
                            || ranges.paragraphsOf(other.to(), other.to()).stream().anyMatch(examples::contains);
                    return edge || (around ? !theirs.containsAll(examples)
                            : theirs.stream().anyMatch(examples::contains));
                });
        boolean rated = rating != null
                && ranges.paragraphsOf(rating.from(), rating.to()).stream().anyMatch(examples::contains);
        boolean offered = choices.stream().flatMap(choice -> choice.options().stream())
                .anyMatch(option -> ranges.paragraphsOf(option.from(), option.to()).stream()
                        .anyMatch(examples::contains));
        return !examples.isEmpty() && !filled && !repeated && !rated && !offered;
    }

    /** A part in examples that go goes with them. */
    private List<TemplatePart> withoutExamples(List<TemplatePart> parts, List<TemplateRepeat> repeats) {
        return parts.stream()
                .filter(part -> repeats.stream().filter(TemplateRepeat::removesExamples)
                        .noneMatch(repeat -> ranges.contains(repeat.examplesFrom(), repeat.examplesTo(),
                                part.paragraph())))
                .toList();
    }

    private List<TemplateChoice> choicesOf(List<ModelChoice> answered) {
        List<TemplateChoice> choices = new ArrayList<>();
        List<TemplateChoiceOption> taken = new ArrayList<>();
        for (ModelChoice choice : withoutNulls(answered)) {
            List<TemplateChoiceOption> options = withoutNulls(choice.options()).stream()
                    .filter(option -> option.from() != null && option.to() != null)
                    .filter(option -> !option.from().contains(".r") && ranges.isRun(option.from(), option.to()))
                    .map(option -> new TemplateChoiceOption(Optional.ofNullable(blankToNull(option.title()))
                            .map(title -> cut(title, LONGEST_SECTION)).orElse(firstWordsOf(option.from())),
                            option.from(), option.to()))
                    .toList();
            boolean apart = true;
            List<TemplateChoiceOption> seen = new ArrayList<>(taken);
            for (TemplateChoiceOption option : options) {
                apart &= seen.stream().noneMatch(other -> overlaps(other.from(), other.to(), option.from(),
                        option.to()));
                seen.add(option);
            }
            if (options.size() < 2 || !apart) {
                drop("choices");
                continue;
            }
            taken.addAll(options);
            int keep = choice.keep() == null || choice.keep() < 0 || choice.keep() >= options.size() ? 0
                    : choice.keep();
            choices.add(new TemplateChoice("choice-" + (choices.size() + 1), options, keep,
                    Boolean.TRUE.equals(choice.sure()), false));
        }
        return choices;
    }

    private @Nullable TemplateRating ratingOf(@Nullable ModelRating rating) {
        if (rating == null) {
            return null;
        }
        if (rating.from() == null || rating.to() == null || !rating.from().contains(".r")
                || !ranges.isRun(rating.from(), rating.to())) {
            drop("rating");
            return null;
        }
        int cells = outline.rows().stream().filter(row -> row.id().equals(rating.from())).mapToInt(OutlineRow::cells)
                .findFirst().orElse(0);
        RatingStyle style = rating.style() == null ? null : ApiValueEnum.fromValue(RatingStyle.class, rating.style());
        List<Integer> levelCells = withoutNulls(rating.levelCells()).stream()
                .filter(cell -> cell >= 1 && cell <= cells).distinct().toList();
        int nameCell = rating.nameCell() == null ? 1 : rating.nameCell();
        if (style == null || nameCell < 1 || nameCell > cells || levelCells.isEmpty()
                || levelCells.contains(nameCell)) {
            drop("rating");
            return null;
        }
        int levelCount = style == RatingStyle.COLUMN_MARK ? levelCells.size()
                : Math.max(withoutNulls(rating.levels()).size(), 2);
        if (levelCount < 2 || levelCount > MOST_LEVELS) {
            drop("rating");
            return null;
        }
        List<String> levels = new ArrayList<>();
        for (int level = 0; level < levelCount; level++) {
            String named = level < withoutNulls(rating.levels()).size() ? rating.levels().get(level) : null;
            levels.add(blankToNull(named) == null ? "" : cut(named, LONGEST_SECTION));
        }
        boolean examples = !Boolean.FALSE.equals(rating.examples());
        boolean sure = Boolean.TRUE.equals(rating.sure()) && levels.stream().anyMatch(level -> !level.isEmpty())
                && !headedInside(rating.from(), rating.to(), cells);
        if (style == RatingStyle.BAR && !barsDrawn(rating.from(), rating.to(), levelCells.getFirst(), examples)) {
            style = RatingStyle.WORD;
            sure = false;
        }
        List<String> rowNames = ranges.rowsBetween(rating.from(), rating.to()).stream()
                .map(row -> outline.paragraphsOfRow(row).stream().map(outline::paragraph).flatMap(Optional::stream)
                        .filter(paragraph -> paragraph.cell() == nameCell).map(OutlineParagraph::text)
                        .filter(text -> !text.isBlank()).findFirst().orElse(""))
                .toList();
        String mark = blankToNull(rating.mark()) == null ? null : cut(rating.mark().strip(), 4);
        return new TemplateRating(rating.from(), rating.to(), nameCell, style == RatingStyle.COLUMN_MARK ? levelCells
                : List.of(levelCells.getFirst()), style, mark, levels, TemplateRating.equalBands(levelCount),
                examples, rowNames, sure, false);
    }

    /** A row of fewer cells among the competencies: a group's heading, which example rows would take with them. */
    private boolean headedInside(String from, String to, int cells) {
        List<String> rows = ranges.rowsBetween(from, to);
        return outline.rows().stream().filter(row -> rows.contains(row.id())).anyMatch(row -> row.cells() < cells);
    }

    /** A bar is the template's own picture, resized: each row it is drawn in must hold one in the level's cell. */
    private boolean barsDrawn(String from, String to, int cell, boolean examples) {
        List<String> rows = ranges.rowsBetween(from, to);
        return !rows.isEmpty() && (examples ? rows.subList(0, 1) : rows).stream()
                .allMatch(row -> outline.paragraphsOfRow(row).stream().map(outline::paragraph)
                        .flatMap(Optional::stream)
                        .anyMatch(paragraph -> paragraph.cell() == cell && paragraph.picture()));
    }

    private List<TemplatePart> partsOf(List<ModelPart> answered, List<TemplateRepeat> repeats,
                                       Set<String> headings) {
        List<TemplatePart> parts = new ArrayList<>();
        Set<String> wholeParagraphs = new HashSet<>();
        Set<String> replaced = new HashSet<>();
        Map<String, String> unreplaced = new HashMap<>();
        for (ModelPart part : withoutNulls(answered)) {
            OutlineParagraph answeredParagraph = part.paragraph() == null ? null
                    : outline.paragraph(part.paragraph()).orElse(null);
            TemplatePartKind kind = part.kind() == null ? null
                    : ApiValueEnum.fromValue(TemplatePartKind.class, part.kind());
            if (kind == TemplatePartKind.REMOVED) {
                kind = TemplatePartKind.UNSUPPORTED;
            }
            boolean overHeading = answeredParagraph != null && blankToNull(part.replace()) == null
                    && writesText(kind) && headings.contains(answeredParagraph.id())
                    && !answeredParagraph.text().isBlank()
                    && TemplateLeftovers.reasonOf(answeredParagraph.text()) == null;
            OutlineParagraph paragraph = overHeading
                    ? blankUnder(answeredParagraph, headings).orElse(answeredParagraph) : answeredParagraph;
            if (paragraph == null || kind == null || wholeParagraphs.contains(paragraph.id())) {
                drop("parts");
                continue;
            }
            String replace = blankToNull(part.replace());
            boolean sure = Boolean.TRUE.equals(part.sure()) && !(overHeading && paragraph == answeredParagraph);
            if (replace != null && !paragraph.text().contains(replace)) {
                replace = null;
                sure = false;
            }
            if (replace == null ? replaced.stream().anyMatch(key -> key.startsWith(paragraph.id() + "|"))
                    : !replaced.add(paragraph.id() + "|" + replace)) {
                drop("parts");
                continue;
            }
            if (replace != null) {
                String left = unreplaced.getOrDefault(paragraph.id(), paragraph.text());
                int at = left.indexOf(replace);
                if (at < 0) {
                    drop("parts");
                    continue;
                }
                unreplaced.put(paragraph.id(), left.substring(0, at) + "\0".repeat(replace.length())
                        + left.substring(at + replace.length()));
            }
            String asks = Optional.ofNullable(blankToNull(part.asks())).map(text -> cut(text, LONGEST_ASKS))
                    .orElseGet(() -> cut(paragraph.text().isBlank() ? "(empty)" : paragraph.text(), LONGEST_ASKS));
            ReportTemplateField field = part.field() == null ? null : fieldOf(part.field()).orElse(null);
            String label = Optional.ofNullable(blankToNull(part.label())).map(text -> cut(text, LONGEST_LABEL))
                    .orElse(null);
            String instruction = Optional.ofNullable(blankToNull(part.instruction()))
                    .map(text -> cut(text, LONGEST_INSTRUCTION)).orElse(null);
            String around = contextOf(paragraph, replace, asks, label, instruction);
            Optional<ReportTemplateField> sensitive = sensitiveAsked(around);
            if (sensitive.isPresent() && field != sensitive.get()) {
                field = sensitive.get();
                kind = TemplatePartKind.VALUE;
                sure = false;
            }
            if (NEVER_FILLED.matcher(around).find()) {
                field = null;
                kind = TemplatePartKind.UNSUPPORTED;
                sure = false;
            }
            if (kind == TemplatePartKind.NARRATIVE && field != null && field.shape() == TemplateFieldShape.LIST) {
                kind = TemplatePartKind.LIST;
            }
            if (kind == TemplatePartKind.LIST && field != null && field.shape() == TemplateFieldShape.TEXT) {
                kind = TemplatePartKind.VALUE;
            } else if (kind == TemplatePartKind.LIST && field == ReportTemplateField.CUSTOM) {
                kind = TemplatePartKind.NARRATIVE;
            }
            if (kind == TemplatePartKind.IMAGE && !paragraph.picture()) {
                kind = TemplatePartKind.UNSUPPORTED;
                sure = false;
            }
            if (field != null && field.sensitive()) {
                instruction = null;
                label = null;
            }
            boolean fills = kind.fills();
            if (fills && field != null && fits(kind, field) && !placed(field, paragraph.id(), repeats)) {
                ReportTemplateField employers = EMPLOYER_LEVEL.get(field);
                field = employers != null && placed(employers, paragraph.id(), repeats) ? employers : null;
                sure = false;
            }
            if (fills && (field == null || !fits(kind, field) || !placed(field, paragraph.id(), repeats)
                    || (field == ReportTemplateField.CUSTOM && (label == null || instruction == null)))) {
                sure = false;
                if (field == null || !fits(kind, field)) {
                    kind = TemplatePartKind.UNSUPPORTED;
                    field = null;
                }
            }
            if (!kind.fills()) {
                field = null;
            }
            if (inUnsureRepeat(paragraph.id(), repeats) || kind == TemplatePartKind.UNSUPPORTED) {
                sure = false;
            }
            TemplateIfEmpty ifEmpty = part.ifEmpty() == null ? null
                    : ApiValueEnum.fromValue(TemplateIfEmpty.class, part.ifEmpty());
            if (ifEmpty == null) {
                ifEmpty = field != null && field.sensitive() ? TemplateIfEmpty.NOT_DISCLOSED : TemplateIfEmpty.HIDE;
            }
            if (replace == null) {
                wholeParagraphs.add(paragraph.id());
            }
            parts.add(new TemplatePart("part-" + (parts.size() + 1), paragraph.id(), replace, kind, field, label,
                    instruction, ifEmpty, asks, Boolean.TRUE.equals(part.guidance()),
                    dropsOf(part.drops(), paragraph.id()), null, sure, false));
        }
        return withoutFilledDrops(parts);
    }

    private static boolean writesText(@Nullable TemplatePartKind kind) {
        return kind == TemplatePartKind.VALUE || kind == TemplatePartKind.NARRATIVE || kind == TemplatePartKind.LIST;
    }

    /**
     * Where text the reading put over a section's heading goes: the empty paragraph right under it, so the heading
     * stays. With none there, the part stays where it was put and waits for the admin.
     */
    private Optional<OutlineParagraph> blankUnder(OutlineParagraph heading, Set<String> headings) {
        List<OutlineParagraph> paragraphs = outline.paragraphs();
        int at = paragraphs.indexOf(heading);
        if (at < 0 || at + 1 >= paragraphs.size()) {
            return Optional.empty();
        }
        OutlineParagraph under = paragraphs.get(at + 1);
        boolean samePart = under.id().substring(0, under.id().indexOf('.'))
                .equals(heading.id().substring(0, heading.id().indexOf('.')));
        return samePart && under.text().isBlank() && !under.picture() && !headings.contains(under.id())
                ? Optional.of(under) : Optional.empty();
    }

    /** No part drops a paragraph another part fills. */
    static List<TemplatePart> withoutFilledDrops(List<TemplatePart> parts) {
        Set<String> filling = new HashSet<>(parts.stream().map(TemplatePart::paragraph).toList());
        return parts.stream()
                .map(part -> part.drops().stream().anyMatch(filling::contains)
                        ? part.withDrops(part.drops().stream().filter(drop -> !filling.contains(drop)).toList())
                        : part)
                .toList();
    }

    /**
     * A custom part written to what it asks: refused where a person's age, family, nationality or gender, or their
     * religion, health or ethnicity, is what the template, the label or the instruction asks for.
     */
    boolean asksWhatIsNeverWritten(TemplatePart part, String label, String instruction) {
        String around = outline.paragraph(part.paragraph())
                .map(paragraph -> contextOf(paragraph, part.replace(), part.asks(), label, instruction))
                .orElse(part.asks() + " " + label + " " + instruction);
        return sensitiveAsked(around).isPresent() || NEVER_FILLED.matcher(around).find();
    }

    /**
     * What a part is asked for: its own words, the label and instruction it is given, the rest of its line where it
     * fills a blank in one, and the short label cells beside it in its table row.
     */
    private String contextOf(OutlineParagraph paragraph, @Nullable String replace, String asks, @Nullable String label,
                             @Nullable String instruction) {
        StringBuilder around = new StringBuilder(asks);
        around.append(' ').append(label == null ? "" : label).append(' ').append(instruction == null ? "" : instruction);
        if (replace != null) {
            around.append(' ').append(paragraph.text().replace(replace, " "));
        }
        if (paragraph.row() != null) {
            outline.paragraphsOfRow(paragraph.row()).stream()
                    .filter(id -> !id.equals(paragraph.id()))
                    .map(outline::paragraph).flatMap(Optional::stream)
                    .map(OutlineParagraph::text)
                    .filter(text -> text.length() <= LONGEST_ROW_LABEL)
                    .forEach(text -> around.append(' ').append(text));
        }
        return around.toString();
    }

    private boolean inUnsureRepeat(String paragraph, List<TemplateRepeat> repeats) {
        return repeats.stream().anyMatch(repeat -> !repeat.sure()
                && ranges.contains(repeat.from(), repeat.to(), paragraph));
    }

    private List<String> dropsOf(List<String> drops, String own) {
        return withoutNulls(drops).stream().distinct()
                .filter(drop -> !drop.equals(own) && outline.positionOf(drop) >= 0)
                .toList();
    }

    /** A child field belongs inside a repeat of its parent; outside one it would print nothing. */
    private boolean placed(ReportTemplateField field, String paragraph, List<TemplateRepeat> repeats) {
        return field.repeat() == null || repeats.stream()
                .anyMatch(repeat -> repeat.field() == field.repeat()
                        && ranges.contains(repeat.from(), repeat.to(), paragraph));
    }

    static boolean fits(TemplatePartKind kind, ReportTemplateField field) {
        return switch (kind) {
            case VALUE -> field.shape() == TemplateFieldShape.TEXT || field.shape() == TemplateFieldShape.PROSE;
            case NARRATIVE -> field.shape() == TemplateFieldShape.PROSE || field.shape() == TemplateFieldShape.TEXT;
            case LIST -> field.shape() == TemplateFieldShape.LIST;
            case IMAGE -> field.shape() == TemplateFieldShape.IMAGE;
            case STATIC, UNSUPPORTED, REMOVED -> false;
        };
    }

    static Optional<ReportTemplateField> sensitiveAsked(String asked) {
        return SENSITIVE_ASKS.stream()
                .filter(entry -> entry.getKey().matcher(asked).find())
                .map(Map.Entry::getValue)
                .findFirst();
    }

    private static Optional<ReportTemplateField> fieldOf(String key) {
        return key == null ? Optional.empty() : ReportTemplateField.ofKey(key.strip());
    }

    private boolean overlaps(String aFrom, String aTo, String bFrom, String bTo) {
        Set<String> a = new HashSet<>(ranges.paragraphsOf(aFrom, aTo));
        return ranges.paragraphsOf(bFrom, bTo).stream().anyMatch(a::contains);
    }

    private String firstWordsOf(String paragraphId) {
        return outline.paragraph(paragraphId).map(OutlineParagraph::text).filter(text -> !text.isBlank())
                .map(text -> cut(text, LONGEST_SECTION)).orElse("Option");
    }

    private static String cut(String text, int longest) {
        String stripped = text.strip();
        return stripped.length() <= longest ? stripped : stripped.substring(0, longest).strip();
    }

    record ModelAnswer(String language, List<ModelSection> sections, List<ModelPart> parts,
                       List<ModelRepeat> repeats, List<ModelChoice> choices, ModelRating rating) {}

    record ModelSection(String title, String from) {}

    record ModelPart(String paragraph, String replace, String kind, String field, String label, String instruction,
                     String asks, Boolean guidance, String ifEmpty, List<String> drops, Boolean sure) {}

    record ModelRepeat(String field, String from, String to, String examplesTo, Boolean sure, List<ModelPart> parts) {

        ModelRepeat(String field, String from, String to, String examplesTo, Boolean sure) {
            this(field, from, to, examplesTo, sure, List.of());
        }
    }

    record ModelChoice(List<ModelOption> options, Integer keep, Boolean sure) {}

    record ModelOption(String title, String from, String to) {}

    record ModelRating(String from, String to, Integer nameCell, List<Integer> levelCells, String style, String mark,
                       List<String> levels, Boolean examples, Boolean sure) {}
}
