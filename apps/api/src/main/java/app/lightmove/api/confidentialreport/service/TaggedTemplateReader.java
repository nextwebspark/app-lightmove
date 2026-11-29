package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportAccent;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField.FieldShape;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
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
 * A template uploaded with its tags in it, read as it is: every tag must be one Uncava fills (a field, a part written
 * to an instruction, a rating level) or every tag one of Standard's own, as in Standard's starting point changed in
 * Word; and the file must draw. A part written to an instruction has none yet, so it waits for the admin.
 */
@Component
class TaggedTemplateReader {

    private static final Pattern TAG_TEXT = Pattern.compile("\\{\\{[^{}]*}}");
    private static final Pattern CUSTOM_AT_TOP = Pattern.compile("custom\\.[a-z][A-Za-z0-9]*");
    private static final Pattern CUSTOM_IN_REPEAT = Pattern.compile("custom[A-Z][A-Za-z0-9]*");
    private static final Pattern LEVEL = Pattern.compile("level|levelBar|levelSymbols|levelIs\\d{1,2}");
    private static final Pattern FIXED_LEVEL = Pattern.compile("ratings\\.r\\d{1,3}\\.(level|levelBar|levelSymbols|"
            + "levelIs\\d{1,2})");
    private static final DocxProperties NO_PROPERTIES = new DocxProperties("", "", "", "");

    private final DocxTemplateRenderer renderer;
    private final Set<String> standardTags;

    TaggedTemplateReader(DocxTemplateRenderer renderer, StandardReportTemplate standard) {
        this.renderer = renderer;
        this.standardTags = pathsOf(DocxOutline.of(DocxPackage.read(standard.branded(ReportAccent.DEFAULT)))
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
                drawable(docx);
                return new TemplateMapping("en", List.of(), List.of(), List.of(), List.of(), null, true, true);
            }
            throw ApiException.withProperty(ErrorCode.REPORT_TEMPLATE_TAGS_UNKNOWN, "tags", List.copyOf(unknown));
        }
        drawable(docx);
        return new TemplateMapping("en", List.of(), parts, repeats, List.of(), null, true, false);
    }

    private void read(TemplateTag tag, OutlineParagraph paragraph, Deque<Open> open, List<TemplatePart> parts,
                      List<TemplateRepeat> repeats, Set<String> unknown) {
        if (tag.kind() == TemplateTagKind.CLOSE) {
            if (!open.isEmpty() && open.peek().path().equals(tag.path())) {
                Open closed = open.pop();
                if (closed.field() != null && closed.field().shape() == FieldShape.REPEAT) {
                    repeats.add(new TemplateRepeat("repeat-" + (repeats.size() + 1), closed.field(),
                            closed.paragraph(), paragraph.id(), true, true));
                }
            }
            return;
        }
        if (".".equals(tag.path())) {
            Open list = open.peek();
            if (list == null || list.field() == null || list.field().shape() != FieldShape.LIST) {
                unknown.add(tag.path());
                return;
            }
            parts.add(part(parts, paragraph, TemplatePartKind.LIST, list.field(), null));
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
        field.filter(found -> found.shape() != FieldShape.LIST && found.shape() != FieldShape.REPEAT)
                .ifPresent(found -> parts.add(part(parts, paragraph,
                        tag.kind() == TemplateTagKind.IMAGE ? TemplatePartKind.IMAGE : kindOf(found), found,
                        found == ReportTemplateField.CUSTOM ? labelOf(tag.path()) : null)));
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
                                     ReportTemplateField field, @Nullable String label) {
        String asks = TAG_TEXT.matcher(paragraph.text()).replaceAll("").strip();
        boolean custom = field == ReportTemplateField.CUSTOM;
        return new TemplatePart("part-" + (parts.size() + 1), paragraph.id(), null, kind, field, label, null,
                field.sensitive() ? TemplateIfEmpty.NOT_DISCLOSED : TemplateIfEmpty.BLANK,
                asks.isEmpty() ? (label == null ? field.label() : label) : asks, false, List.of(), !custom, false);
    }

    private static TemplatePartKind kindOf(ReportTemplateField field) {
        return field.shape() == FieldShape.PROSE ? TemplatePartKind.NARRATIVE : TemplatePartKind.VALUE;
    }

    /** {@code custom.reasonForChange} → "Reason for change". */
    private static String labelOf(String path) {
        String name = path.startsWith("custom.") ? path.substring("custom.".length())
                : path.substring("custom".length());
        String spaced = name.replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    private void drawable(byte[] docx) {
        try {
            renderer.render(docx, TemplateFields.builder().build(), NO_PROPERTIES);
        } catch (TemplateSyntaxException broken) {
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
            return field != null && field.shape() == FieldShape.REPEAT;
        }
    }
}
