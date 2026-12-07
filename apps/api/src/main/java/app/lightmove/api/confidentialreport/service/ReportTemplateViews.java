package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.dto.ReportTemplateResponse;
import app.lightmove.api.confidentialreport.dto.ReportTemplateSummaryResponse;
import app.lightmove.api.confidentialreport.dto.TemplateChoiceResponse;
import app.lightmove.api.confidentialreport.dto.TemplateFieldResponse;
import app.lightmove.api.confidentialreport.dto.TemplateLeftoverResponse;
import app.lightmove.api.confidentialreport.dto.TemplatePartResponse;
import app.lightmove.api.confidentialreport.dto.TemplateRatingResponse;
import app.lightmove.api.confidentialreport.dto.TemplateRepeatResponse;
import app.lightmove.api.confidentialreport.dto.TemplateSectionResponse;
import app.lightmove.api.confidentialreport.model.ReportTemplate;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TemplateChoice;
import app.lightmove.api.confidentialreport.model.TemplateChoiceOption;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplateOutline;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.confidentialreport.model.TemplateSection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * An uploaded template as the Settings list and the field review page read it. A part, repeat or choice belongs to the
 * last of the template's sections that starts before it; those in a header or footer to a section of their own.
 */
final class ReportTemplateViews {

    static final String HEADERS_AND_FOOTERS = "Headers and footers";
    static final String BEFORE_ANY_SECTION = "Beginning";

    private ReportTemplateViews() {
    }

    static ReportTemplateSummaryResponse summaryOf(ReportTemplate template, @Nullable ReportTemplateVersion version,
                                                   boolean isDefault) {
        TemplateMapping mapping = version == null ? null : version.getMapping();
        return new ReportTemplateSummaryResponse(template.getId(), template.getName(), template.getStatus().value(),
                template.getLanguage(), isDefault, version == null ? null : version.getReadStatus().value(),
                version == null || version.getReadFailure() == null ? null : version.getReadFailure().value(),
                mapping == null ? 0 : mapping.filled(), mapping == null ? 0 : mapping.unconfirmed(),
                version == null ? null : version.getFileName(), template.getCreatedAt(), template.getUpdatedAt());
    }

    static ReportTemplateResponse of(ReportTemplate template, ReportTemplateVersion version, boolean isDefault) {
        TemplateMapping mapping = version.getMapping();
        List<TemplateSectionResponse> sections = mapping == null ? List.of()
                : sectionsOf(mapping, version.getOutline());
        return new ReportTemplateResponse(template.getId(), template.getName(), template.getStatus().value(),
                template.getLanguage(), isDefault, version.changeToken(), version.getVersionNo(), version.getFileName(),
                version.getReadStatus().value(),
                version.getReadFailure() == null ? null : version.getReadFailure().value(), version.getHint(),
                version.isTaggedByHand(), mapping != null && mapping.standardTags(), version.getFontWarnings(),
                template.attachedByDefault().stream().map(ApiValueEnum::value).toList(),
                mapping == null ? 0 : mapping.filled(), mapping == null ? 0 : mapping.unconfirmed(), sections,
                mapping == null || mapping.rating() == null ? null : ratingOf(mapping.rating()),
                mapping == null ? List.of() : leftoversOf(mapping, version.getOutline()), fields(),
                version.getUpdatedAt());
    }

    static List<TemplateFieldResponse> fields() {
        return Arrays.stream(ReportTemplateField.values())
                .map(field -> new TemplateFieldResponse(field.value(), field.label(),
                        field.shape().value(),
                        field.repeat() == null ? null : field.repeat().value(), field.sensitive()))
                .toList();
    }

    private static List<TemplateSectionResponse> sectionsOf(TemplateMapping mapping, TemplateOutline outline) {
        Map<String, Grouped> groups = new LinkedHashMap<>();
        groups.put(BEFORE_ANY_SECTION, new Grouped());
        mapping.sections().forEach(section -> groups.putIfAbsent(section.title(), new Grouped()));
        groups.put(HEADERS_AND_FOOTERS, new Grouped());
        TemplateRanges ranges = new TemplateRanges(outline);
        for (TemplatePart part : mapping.parts()) {
            groups.get(sectionOf(part.paragraph(), mapping.sections(), outline)).parts
                    .add(partOf(part, mapping, outline, ranges));
        }
        for (TemplateRepeat repeat : mapping.repeats()) {
            groups.get(sectionOf(repeat.from(), mapping.sections(), outline)).repeats
                    .add(repeatOf(repeat, mapping, ranges));
        }
        for (TemplateChoice choice : mapping.choices()) {
            groups.get(sectionOf(choice.options().getFirst().from(), mapping.sections(), outline)).choices
                    .add(new TemplateChoiceResponse(choice.id(),
                            choice.options().stream().map(TemplateChoiceOption::title).toList(), choice.keep(),
                            !choice.sure() && !choice.confirmed(), choice.confirmed()));
        }
        List<TemplateSectionResponse> sections = new ArrayList<>();
        groups.forEach((title, grouped) -> {
            if (!grouped.isEmpty()) {
                sections.add(new TemplateSectionResponse(title, grouped.parts, grouped.repeats, grouped.choices));
            }
        });
        return sections;
    }

    private static String sectionOf(String id, List<TemplateSection> sections, TemplateOutline outline) {
        if (!id.startsWith("d.")) {
            return HEADERS_AND_FOOTERS;
        }
        int at = outline.positionOf(id);
        String title = BEFORE_ANY_SECTION;
        for (TemplateSection section : sections) {
            if (outline.positionOf(section.from()) <= at) {
                title = section.title();
            }
        }
        return title;
    }

    private static TemplatePartResponse partOf(TemplatePart part, TemplateMapping mapping, TemplateOutline outline,
                                               TemplateRanges ranges) {
        ReportTemplateField field = part.field();
        List<String> within = mapping.repeats().stream()
                .filter(repeat -> ranges.contains(repeat.from(), repeat.to(), part.paragraph()))
                .sorted(Comparator.comparingInt((TemplateRepeat repeat) -> -ranges.paragraphsOf(repeat.from(),
                        repeat.to()).size()))
                .map(repeat -> repeat.field().value())
                .toList();
        return new TemplatePartResponse(part.id(), part.asks(), part.kind().value(),
                field == null ? null : field.value(), field == null ? null : field.label(), part.label(),
                part.instruction(), part.ifEmpty().value(), part.guidance(), field != null && field.sensitive(),
                within, outline.pictures().contains(part.paragraph()), !part.settled(), part.confirmed());
    }

    private static TemplateRepeatResponse repeatOf(TemplateRepeat repeat, TemplateMapping mapping,
                                                   TemplateRanges ranges) {
        int examples = 0;
        if (repeat.hasExamples()) {
            int unit = repeat.overRows() ? ranges.rowsBetween(repeat.from(), repeat.to()).size()
                    : ranges.paragraphsOf(repeat.from(), repeat.to()).size();
            int all = repeat.overRows() ? ranges.rowsBetween(repeat.examplesFrom(), repeat.examplesTo()).size()
                    : ranges.paragraphsOf(repeat.examplesFrom(), repeat.examplesTo()).size();
            examples = Math.max(1, Math.round((float) all / Math.max(unit, 1)));
        }
        boolean filled = mapping.parts().stream().filter(TemplatePart::fills)
                .anyMatch(part -> ranges.contains(repeat.from(), repeat.to(), part.paragraph()));
        return new TemplateRepeatResponse(repeat.id(), repeat.field().value(), repeat.field().label(),
                repeat.overRows(), examples, repeat.keepExamples(), filled, !repeat.settled(), repeat.confirmed());
    }

    private static List<TemplateLeftoverResponse> leftoversOf(TemplateMapping mapping, TemplateOutline outline) {
        return mapping.leftovers().stream()
                .map(leftover -> new TemplateLeftoverResponse(leftover.paragraph(),
                        sectionOf(leftover.paragraph(), mapping.sections(), outline), leftover.text(),
                        leftover.reason().value(), leftover.decision() == null ? null : leftover.decision().value()))
                .toList();
    }

    private static TemplateRatingResponse ratingOf(TemplateRating rating) {
        return new TemplateRatingResponse(rating.levels(), rating.style().value(), rating.bands(), rating.examples(),
                rating.rowNames(), !rating.sure() && !rating.confirmed(), rating.confirmed());
    }

    private static final class Grouped {
        private final List<TemplatePartResponse> parts = new ArrayList<>();
        private final List<TemplateRepeatResponse> repeats = new ArrayList<>();
        private final List<TemplateChoiceResponse> choices = new ArrayList<>();

        private boolean isEmpty() {
            return parts.isEmpty() && repeats.isEmpty() && choices.isEmpty();
        }
    }
}
