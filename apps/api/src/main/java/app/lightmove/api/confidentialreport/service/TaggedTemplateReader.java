package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportAccent;
import app.lightmove.api.confidentialreport.constant.ReportLogoKind;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateFieldShape;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.ReportBranding;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.core.docx.constant.TemplateTagKind;
import app.lightmove.api.core.docx.model.DocxProperties;
import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.model.TemplateSyntaxException;
import app.lightmove.api.core.docx.model.TemplateTag;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.docx.service.DocxTemplateRenderer;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * A template uploaded with its tags in it, read as it is: its tags all Uncava's fields, or all Standard's own (its
 * starting point changed in Word), and the file must draw. A custom part has no instruction yet, so it waits.
 */
@Component
class TaggedTemplateReader {

    private static final Pattern TAG_TEXT = Pattern.compile("\\{\\{[^{}]*}}");
    private static final Pattern CUSTOM_AT_TOP = Pattern.compile("custom\\.[a-z][A-Za-z0-9]*");
    private static final Pattern CUSTOM_IN_REPEAT = Pattern.compile("custom[A-Z][A-Za-z0-9]*");
    private static final Pattern LEVEL = Pattern.compile("level|levelBar|levelSymbols|levelIs\\d{1,2}");
    private static final Pattern FIXED_LEVEL = Pattern.compile("ratings\\.r\\d{1,3}\\.(level|levelBar|levelSymbols|"
            + "levelIs\\d{1,2})");

    private final DocxTemplateRenderer renderer;
    private final Set<String> standardTags;

    TaggedTemplateReader(DocxTemplateRenderer renderer, StandardReportTemplate standard) {
        this.renderer = renderer;
        this.standardTags = pathsOf(DocxOutline.of(DocxPackage.read(standard.shipped()))
                .tags());
    }

    static boolean isTagged(DocxOutline outline) {
        return !outline.tags().isEmpty();
    }

    TemplateMapping read(byte[] docx) {
        DocxOutline outline = DocxOutline.of(DocxPackage.read(docx));
        Set<String> unknown = new TreeSet<>();
        List<TemplatePart> parts = new ArrayList<>();
        List<TemplateRepeat> repeats = new ArrayList<>();
        Deque<Open> open = new ArrayDeque<>();
        for (OutlineParagraph paragraph : outline.paragraphs()) {
            for (TemplateTag tag : outline.tagsOf(paragraph.id())) {
                read(tag, paragraph, open, parts, repeats, unknown);
            }
        }
        if (!unknown.isEmpty()) {
            if (standardTags.containsAll(pathsOf(outline.tags()))) {
                TemplateMapping standard = new TemplateMapping("en", List.of(), List.of(), List.of(), List.of(),
                        null, true, true);
                drawable(docx, standard, outline);
                return standard;
            }
            throw ApiException.withProperty(ErrorCode.REPORT_TEMPLATE_TAGS_UNKNOWN, "tags", List.copyOf(unknown));
        }
        TemplateMapping mapping = new TemplateMapping("en", List.of(), parts, repeats, List.of(), null, true, false);
        drawable(docx, mapping, outline);
        return mapping;
    }

    private void read(TemplateTag tag, OutlineParagraph paragraph, Deque<Open> open, List<TemplatePart> parts,
                      List<TemplateRepeat> repeats, Set<String> unknown) {
        if (tag.kind() == TemplateTagKind.CLOSE) {
            if (!open.isEmpty() && open.peek().path().equals(tag.path())) {
                Open closed = open.pop();
                if (closed.field() != null && closed.field().shape() == TemplateFieldShape.REPEAT) {
                    repeats.add(new TemplateRepeat("repeat-" + (repeats.size() + 1), closed.field(),
                            closed.paragraph(), paragraph.id(), true));
                }
            }
            return;
        }
        if (".".equals(tag.path())) {
            Open list = open.peek();
            if (list == null || list.field() == null || list.field().shape() != TemplateFieldShape.LIST) {
                unknown.add(tag.path());
                return;
            }
            parts.add(part(parts, paragraph, TemplatePartKind.LIST, list.field(), null, null));
            return;
        }
        Optional<ReportTemplateField> field = resolve(tag.path(), open);
        boolean known = field.isPresent() || isLevel(tag.path(), open);
        if (!known) {
            unknown.add(tag.path());
        }
        if (tag.opens()) {
            open.push(new Open(tag.path(), field.orElse(null), paragraph.id()));
            return;
        }
        field.filter(found -> found.shape() != TemplateFieldShape.LIST && found.shape() != TemplateFieldShape.REPEAT)
                .ifPresent(found -> parts.add(part(parts, paragraph,
                        tag.kind() == TemplateTagKind.IMAGE ? TemplatePartKind.IMAGE : kindOf(found), found,
                        found == ReportTemplateField.CUSTOM ? labelOf(tag.path()) : null,
                        found == ReportTemplateField.CUSTOM ? tag.path() : null)));
    }

    private static Optional<ReportTemplateField> resolve(String path, Deque<Open> open) {
        if (CUSTOM_AT_TOP.matcher(path).matches()
                || (CUSTOM_IN_REPEAT.matcher(path).matches() && open.stream().anyMatch(Open::isRepeat))) {
            return Optional.of(ReportTemplateField.CUSTOM);
        }
        for (Open section : open) {
            if (section.isRepeat()) {
                Optional<ReportTemplateField> inRepeat = ReportTemplateField.ofTag(path, section.field());
                if (inRepeat.isPresent()) {
                    return inRepeat;
                }
            }
        }
        return ReportTemplateField.ofKey(path).filter(field -> field.repeat() == null);
    }

    private static boolean isLevel(String path, Deque<Open> open) {
        boolean inCompetencies = open.stream().anyMatch(section -> section.field() == ReportTemplateField.COMPETENCIES);
        return (inCompetencies && LEVEL.matcher(path).matches()) || FIXED_LEVEL.matcher(path).matches();
    }

    private static TemplatePart part(List<TemplatePart> parts, OutlineParagraph paragraph, TemplatePartKind kind,
                                     ReportTemplateField field, @Nullable String label, @Nullable String tag) {
        String asks = TAG_TEXT.matcher(paragraph.text()).replaceAll("").strip();
        boolean custom = field == ReportTemplateField.CUSTOM;
        return new TemplatePart("part-" + (parts.size() + 1), paragraph.id(), null, kind, field, label, null,
                field.sensitive() ? TemplateIfEmpty.NOT_DISCLOSED : TemplateIfEmpty.BLANK,
                asks.isEmpty() ? (label == null ? field.label() : label) : asks, false, List.of(), tag, !custom, false);
    }

    private static TemplatePartKind kindOf(ReportTemplateField field) {
        return field.shape() == TemplateFieldShape.PROSE ? TemplatePartKind.NARRATIVE : TemplatePartKind.VALUE;
    }

    /** {@code custom.reasonForChange} → "Reason for change". */
    private static String labelOf(String path) {
        String name = path.startsWith("custom.") ? path.substring("custom.".length())
                : path.substring("custom".length());
        String spaced = name.replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    /**
     * Drawn empty and with every section filled, so a tag misplaced inside a section is found too: Standard's own tags
     * as Create draws them, once for each kind of firm logo, since each kind opens its own section.
     */
    private void drawable(byte[] docx, TemplateMapping mapping, DocxOutline outline) {
        try {
            renderer.render(docx, TemplateFields.builder().build(), DocxProperties.NONE);
            if (mapping.standardTags()) {
                ConfidentialReport sample = TemplateReportFields.probeReport();
                for (ReportLogoKind logo : ReportLogoKind.values()) {
                    renderer.render(docx, StandardReportFields.of(sample, new ReportBranding("Firm",
                            SampleConfidentialReport.logoOf(logo), ReportAccent.DEFAULT, true), ReportLabels.shipped()),
                            DocxProperties.NONE);
                }
                return;
            }
            renderer.render(docx, TemplateReportFields.probe(mapping, TemplateTagger.customTags(mapping,
                    TemplateRanges.of(outline))), DocxProperties.NONE);
        } catch (TemplateSyntaxException | IllegalArgumentException broken) {
            throw ApiException.userFacing(ErrorCode.REPORT_TEMPLATE_TAGS_BROKEN,
                    "The template's tags do not pair up. Check each {{#…}} has its {{/…}}, then upload it again.",
                    broken.getMessage());
        }
    }

    private static Set<String> pathsOf(List<TemplateTag> tags) {
        Set<String> paths = new TreeSet<>();
        tags.stream().map(TemplateTag::path).filter(path -> !".".equals(path)).forEach(paths::add);
        return paths;
    }

    private record Open(String path, @Nullable ReportTemplateField field, String paragraph) {

        boolean isRepeat() {
            return field != null && field.shape() == TemplateFieldShape.REPEAT;
        }
    }
}
