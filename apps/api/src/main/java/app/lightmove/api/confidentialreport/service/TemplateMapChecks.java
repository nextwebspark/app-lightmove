package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.withoutNulls;
import static app.lightmove.api.core.text.service.SuppliedText.blankToNull;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.RatingStyle;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField.FieldShape;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.model.TemplateChoice;
import app.lightmove.api.confidentialreport.model.TemplateChoice.ChoiceOption;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.confidentialreport.model.TemplateSection;
import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.model.OutlineRow;
import app.lightmove.api.core.docx.service.DocxOutline;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The model's reading of a template, held to the template: every id it names is in the outline, every word it replaces
 * is in its paragraph, every field is one Uncava fills and fits the part, every repeat is a run of one table or one
 * part and nests in its parent, every choice's options are runs that do not overlap. What does not hold is dropped, or
 * kept and marked unsure for the admin. A part that asks for a person's age, marital status, nationality, gender or the
 * like is only ever filled from the matching field, never written.
 */
final class TemplateMapChecks {

    static final int LONGEST_LABEL = 80;
    static final int LONGEST_INSTRUCTION = 500;
    static final int LONGEST_ASKS = 120;
    static final int LONGEST_SECTION = 60;
    private static final int MOST_LEVELS = 10;
    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2,3}");
    private static final Map<Pattern, ReportTemplateField> SENSITIVE_ASKS = Map.of(
            Pattern.compile("(?i)\\b(born|birth|age|ages|year of birth|wiek|urodz)"), ReportTemplateField.CANDIDATE_AGE,
            Pattern.compile("(?i)\\b(marital|married|spouse|children|family|stan cywilny)"),
            ReportTemplateField.CANDIDATE_MARITAL_STATUS,
            Pattern.compile("(?i)\\b(nationality|citizenship|narodowo|obywatel)"),
            ReportTemplateField.CANDIDATE_NATIONALITY,
            Pattern.compile("(?i)\\b(gender|sex|płeć)\\b"), ReportTemplateField.CANDIDATE_GENDER);
    private static final Pattern NEVER_FILLED = Pattern.compile("(?i)\\b(religio|health|disabilit|ethnic|race)");

    private final DocxOutline outline;
    private final TemplateRanges ranges;

    TemplateMapChecks(DocxOutline outline) {
        this.outline = outline;
        this.ranges = new TemplateRanges(outline);
    }

    TemplateMapping checked(ModelAnswer answer) {
        List<TemplateRepeat> repeats = repeatsOf(answer.repeats());
        List<TemplateChoice> choices = choicesOf(answer.choices());
        TemplateRating rating = ratingOf(answer.rating());
        List<TemplatePart> parts = partsOf(answer.parts(), repeats);
        String language = Optional.ofNullable(blankToNull(answer.language())).map(code -> code.toLowerCase(Locale.ROOT))
                .filter(code -> LANGUAGE.matcher(code).matches()).orElse("en");
        return new TemplateMapping(language, sectionsOf(answer.sections()), parts, repeats, choices, rating, false,
                false);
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
        for (ModelRepeat repeat : withoutNulls(answered)) {
            ReportTemplateField field = fieldOf(repeat.field()).filter(found -> found.shape() == FieldShape.REPEAT)
                    .orElse(null);
            if (field == null || repeat.from() == null || repeat.to() == null
                    || !ranges.isRun(repeat.from(), repeat.to())) {
                continue;
            }
            boolean placed = field.repeat() == null || repeats.stream()
                    .anyMatch(outer -> outer.field() == field.repeat()
                            && ranges.within(repeat.from(), repeat.to(), outer.from(), outer.to()));
            boolean crosses = repeats.stream().anyMatch(other -> overlaps(other.from(), other.to(), repeat.from(),
                    repeat.to()) && !ranges.within(repeat.from(), repeat.to(), other.from(), other.to())
                    && !ranges.within(other.from(), other.to(), repeat.from(), repeat.to()));
            if (!placed || crosses || repeats.stream().anyMatch(other -> other.field() == field)) {
                continue;
            }
            repeats.add(new TemplateRepeat("repeat-" + (repeats.size() + 1), field, repeat.from(), repeat.to(),
                    Boolean.TRUE.equals(repeat.sure()), false));
        }
        return repeats;
    }

    private List<TemplateChoice> choicesOf(List<ModelChoice> answered) {
        List<TemplateChoice> choices = new ArrayList<>();
        List<ChoiceOption> taken = new ArrayList<>();
        for (ModelChoice choice : withoutNulls(answered)) {
            List<ChoiceOption> options = withoutNulls(choice.options()).stream()
                    .filter(option -> option.from() != null && option.to() != null)
                    .filter(option -> !option.from().contains(".r") && ranges.isRun(option.from(), option.to()))
                    .map(option -> new ChoiceOption(Optional.ofNullable(blankToNull(option.title()))
                            .map(title -> cut(title, LONGEST_SECTION)).orElse(firstWordsOf(option.from())),
                            option.from(), option.to()))
                    .toList();
            boolean apart = true;
            List<ChoiceOption> seen = new ArrayList<>(taken);
            for (ChoiceOption option : options) {
                apart &= seen.stream().noneMatch(other -> overlaps(other.from(), other.to(), option.from(),
                        option.to()));
                seen.add(option);
            }
            if (options.size() < 2 || !apart) {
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
        if (rating == null || rating.from() == null || rating.to() == null || !rating.from().contains(".r")
                || !ranges.isRun(rating.from(), rating.to())) {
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
            return null;
        }
        int levelCount = style == RatingStyle.COLUMN_MARK ? levelCells.size()
                : Math.max(withoutNulls(rating.levels()).size(), 2);
        if (levelCount < 2 || levelCount > MOST_LEVELS) {
            return null;
        }
        List<String> levels = new ArrayList<>();
        for (int level = 0; level < levelCount; level++) {
            String named = level < withoutNulls(rating.levels()).size() ? rating.levels().get(level) : null;
            levels.add(blankToNull(named) == null ? "" : cut(named, LONGEST_SECTION));
        }
        boolean examples = !Boolean.FALSE.equals(rating.examples());
        List<String> fixedRows = examples ? List.of() : ranges.rowsBetween(rating.from(), rating.to()).stream()
                .map(row -> outline.paragraphsOfRow(row).stream().map(outline::paragraph).flatMap(Optional::stream)
                        .filter(paragraph -> paragraph.cell() == nameCell).map(OutlineParagraph::text)
                        .filter(text -> !text.isBlank()).findFirst().orElse(""))
                .toList();
        String mark = blankToNull(rating.mark()) == null ? null : cut(rating.mark().strip(), 4);
        return new TemplateRating(rating.from(), rating.to(), nameCell, style == RatingStyle.COLUMN_MARK ? levelCells
                : List.of(levelCells.getFirst()), style, mark, levels, TemplateRating.equalBands(levelCount),
                examples, fixedRows, Boolean.TRUE.equals(rating.sure()), false);
    }

    private List<TemplatePart> partsOf(List<ModelPart> answered, List<TemplateRepeat> repeats) {
        List<TemplatePart> parts = new ArrayList<>();
        Set<String> wholeParagraphs = new HashSet<>();
        Set<String> replaced = new HashSet<>();
        for (ModelPart part : withoutNulls(answered)) {
            OutlineParagraph paragraph = part.paragraph() == null ? null
                    : outline.paragraph(part.paragraph()).orElse(null);
            TemplatePartKind kind = part.kind() == null ? null
                    : ApiValueEnum.fromValue(TemplatePartKind.class, part.kind());
            if (paragraph == null || kind == null || wholeParagraphs.contains(paragraph.id())) {
                continue;
            }
            String replace = blankToNull(part.replace());
            boolean sure = Boolean.TRUE.equals(part.sure());
            if (replace != null && !paragraph.text().contains(replace)) {
                replace = null;
                sure = false;
            }
            if (replace == null ? replaced.stream().anyMatch(key -> key.startsWith(paragraph.id() + "|"))
                    : !replaced.add(paragraph.id() + "|" + replace)) {
                continue;
            }
            String asks = Optional.ofNullable(blankToNull(part.asks())).map(text -> cut(text, LONGEST_ASKS))
                    .orElseGet(() -> cut(paragraph.text().isBlank() ? "(empty)" : paragraph.text(), LONGEST_ASKS));
            ReportTemplateField field = part.field() == null ? null : fieldOf(part.field()).orElse(null);
            String label = Optional.ofNullable(blankToNull(part.label())).map(text -> cut(text, LONGEST_LABEL))
                    .orElse(null);
            String instruction = Optional.ofNullable(blankToNull(part.instruction()))
                    .map(text -> cut(text, LONGEST_INSTRUCTION)).orElse(null);
            Optional<ReportTemplateField> sensitive = sensitiveAsked(asks + " " + (label == null ? "" : label));
            if (sensitive.isPresent() && field != sensitive.get()) {
                field = sensitive.get();
                kind = TemplatePartKind.VALUE;
                sure = false;
            }
            if (NEVER_FILLED.matcher(asks).find()) {
                field = null;
                kind = TemplatePartKind.STATIC;
            }
            if (field != null && field.sensitive()) {
                instruction = null;
                label = null;
            }
            boolean fills = kind != TemplatePartKind.STATIC && kind != TemplatePartKind.UNSUPPORTED;
            if (fills && (field == null || !fits(kind, field) || !placed(field, paragraph.id(), repeats)
                    || (field == ReportTemplateField.CUSTOM && (label == null || instruction == null)))) {
                sure = false;
                if (field == null || !fits(kind, field)) {
                    kind = TemplatePartKind.UNSUPPORTED;
                    field = null;
                }
            }
            if (kind == TemplatePartKind.STATIC || kind == TemplatePartKind.UNSUPPORTED) {
                field = null;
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
                    dropsOf(part.drops(), paragraph.id()), sure, false));
        }
        Set<String> filling = new HashSet<>(parts.stream().map(TemplatePart::paragraph).toList());
        return parts.stream()
                .map(part -> part.drops().stream().anyMatch(filling::contains) ? withoutDrops(part, filling) : part)
                .toList();
    }

    private List<String> dropsOf(List<String> drops, String own) {
        return withoutNulls(drops).stream().distinct()
                .filter(drop -> !drop.equals(own) && outline.positionOf(drop) >= 0)
                .toList();
    }

    private static TemplatePart withoutDrops(TemplatePart part, Set<String> filling) {
        return new TemplatePart(part.id(), part.paragraph(), part.replace(), part.kind(), part.field(), part.label(),
                part.instruction(), part.ifEmpty(), part.asks(), part.guidance(),
                part.drops().stream().filter(drop -> !filling.contains(drop)).toList(), part.sure(), part.confirmed());
    }

    /** A child field belongs inside a repeat of its parent; outside one it would print nothing. */
    private boolean placed(ReportTemplateField field, String paragraph, List<TemplateRepeat> repeats) {
        return field.repeat() == null || repeats.stream()
                .anyMatch(repeat -> repeat.field() == field.repeat()
                        && ranges.contains(repeat.from(), repeat.to(), paragraph));
    }

    static boolean fits(TemplatePartKind kind, ReportTemplateField field) {
        return switch (kind) {
            case VALUE -> field.shape() == FieldShape.TEXT || field.shape() == FieldShape.PROSE;
            case NARRATIVE -> field.shape() == FieldShape.PROSE || field.shape() == FieldShape.TEXT
                    || field.shape() == FieldShape.LIST;
            case LIST -> field.shape() == FieldShape.LIST;
            case IMAGE -> field.shape() == FieldShape.IMAGE;
            case STATIC, UNSUPPORTED -> false;
        };
    }

    static Optional<ReportTemplateField> sensitiveAsked(String asked) {
        return SENSITIVE_ASKS.entrySet().stream()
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

    record ModelRepeat(String field, String from, String to, Boolean sure) {}

    record ModelChoice(List<ModelOption> options, Integer keep, Boolean sure) {}

    record ModelOption(String title, String from, String to) {}

    record ModelRating(String from, String to, Integer nameCell, List<Integer> levelCells, String style, String mark,
                       List<String> levels, Boolean examples, Boolean sure) {}
}
