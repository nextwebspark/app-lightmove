package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.dto.ReportTemplateResponse;
import app.lightmove.api.confidentialreport.dto.ReportTemplateSummaryResponse;
import app.lightmove.api.confidentialreport.dto.TemplateChoiceResponse;
import app.lightmove.api.confidentialreport.dto.TemplateFieldResponse;
import app.lightmove.api.confidentialreport.dto.TemplatePartResponse;
import app.lightmove.api.confidentialreport.dto.TemplateRatingResponse;
import app.lightmove.api.confidentialreport.dto.TemplateRepeatResponse;
import app.lightmove.api.confidentialreport.dto.TemplateSectionResponse;
import app.lightmove.api.confidentialreport.model.ReportTemplate;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TemplateChoice;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.confidentialreport.model.TemplateSection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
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

    /** {@code positionOf}: where a paragraph, or a row's first paragraph, comes in the file as uploaded. */
    static ReportTemplateResponse of(ReportTemplate template, ReportTemplateVersion version, boolean isDefault,
                                     Function<String, Integer> positionOf) {
        TemplateMapping mapping = version.getMapping();
        List<TemplateSectionResponse> sections = mapping == null ? List.of() : sectionsOf(mapping, positionOf);
        return new ReportTemplateResponse(template.getId(), template.getName(), template.getStatus().value(),
                template.getLanguage(), isDefault, version.getVersion(), version.getVersionNo(), version.getFileName(),
                version.getReadStatus().value(),
                version.getReadFailure() == null ? null : version.getReadFailure().value(), version.getHint(),
                version.isTaggedByHand(), mapping != null && mapping.standardTags(), version.getFontWarnings(),
                template.attachedByDefault().stream().map(ApiValueEnum::value).toList(),
                mapping == null ? 0 : mapping.filled(), mapping == null ? 0 : mapping.unconfirmed(), sections,
                mapping == null || mapping.rating() == null ? null : ratingOf(mapping.rating()), fields(),
                version.getUpdatedAt());
    }

    static List<TemplateFieldResponse> fields() {
        return Arrays.stream(ReportTemplateField.values())
                .map(field -> new TemplateFieldResponse(field.value(), field.label(),
                        field.shape().name().toLowerCase(Locale.ROOT),
                        field.repeat() == null ? null : field.repeat().value(), field.sensitive()))
                .toList();
    }

    private static List<TemplateSectionResponse> sectionsOf(TemplateMapping mapping,
                                                            Function<String, Integer> positionOf) {
        Map<String, Grouped> groups = new LinkedHashMap<>();
        groups.put(BEFORE_ANY_SECTION, new Grouped());
        mapping.sections().forEach(section -> groups.putIfAbsent(section.title(), new Grouped()));
        groups.put(HEADERS_AND_FOOTERS, new Grouped());
        for (TemplatePart part : mapping.parts()) {
            groups.get(sectionOf(part.paragraph(), mapping.sections(), positionOf)).parts.add(partOf(part, mapping));
        }
        for (TemplateRepeat repeat : mapping.repeats()) {
            groups.get(sectionOf(repeat.from(), mapping.sections(), positionOf)).repeats
                    .add(new TemplateRepeatResponse(repeat.id(), repeat.field().value(), repeat.field().label(),
                            repeat.overRows(), !repeat.sure() && !repeat.confirmed()));
        }
        for (TemplateChoice choice : mapping.choices()) {
            groups.get(sectionOf(choice.options().getFirst().from(), mapping.sections(), positionOf)).choices
                    .add(new TemplateChoiceResponse(choice.id(),
                            choice.options().stream().map(TemplateChoice.ChoiceOption::title).toList(), choice.keep(),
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

    private static String sectionOf(String id, List<TemplateSection> sections, Function<String, Integer> positionOf) {
        if (!id.startsWith("d.")) {
            return HEADERS_AND_FOOTERS;
        }
        int at = positionOf.apply(id);
        String title = BEFORE_ANY_SECTION;
        for (TemplateSection section : sections) {
            if (positionOf.apply(section.from()) <= at) {
                title = section.title();
            }
        }
        return title;
    }

    private static TemplatePartResponse partOf(TemplatePart part, TemplateMapping mapping) {
        ReportTemplateField field = part.field();
        String repeat = field == null || field.repeat() == null ? null : field.repeat().value();
        return new TemplatePartResponse(part.id(), part.asks(), part.kind().value(),
                field == null ? null : field.value(), field == null ? null : field.label(), part.label(),
                part.instruction(), part.ifEmpty().value(), part.guidance(), field != null && field.sensitive(),
                repeat, !part.settled(), part.confirmed());
    }

    private static TemplateRatingResponse ratingOf(TemplateRating rating) {
        return new TemplateRatingResponse(rating.levels(), rating.style().value(), rating.bands(), rating.examples(),
                rating.fixedRows(), !rating.sure() && !rating.confirmed(), rating.confirmed());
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
