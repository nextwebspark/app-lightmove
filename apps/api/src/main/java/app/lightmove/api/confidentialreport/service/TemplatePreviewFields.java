package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.model.ReportBranding;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.model.TemplateFieldsBuilder;
import app.lightmove.api.core.docx.model.TemplateImage;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * An uploaded template's fields filled for its preview, on the same fictional candidate Standard's preview draws: every
 * field Uncava fills, a part written to an instruction shown as what the AI would be asked, the rating drawn from
 * invented scores in the template's own bands. A sensitive field holds nothing, as it usually does, so the preview
 * shows what an empty one does.
 */
final class TemplatePreviewFields {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
    private static final String NOT_DISCLOSED = "Not disclosed";
    private static final List<String[]> COMPETENCIES = List.of(
            new String[] {"Strategic leadership", "30%", "8"},
            new String[] {"Treasury and capital markets", "25%", "7"},
            new String[] {"Stakeholder influence", "25%", "6"},
            new String[] {"Risk and controls", "20%", "9"});

    private TemplatePreviewFields() {
    }

    static TemplateFields of(TemplateMapping mapping, Map<String, String> customTags, ReportBranding branding,
                             ReportConsultant consultant, LocalDate date, String clientLabel) {
        Map<String, String> custom = new LinkedHashMap<>();
        customTags.forEach((partId, tag) -> custom.put(tag, mapping.parts().stream()
                .filter(part -> part.id().equals(partId)).findFirst().map(TemplatePreviewFields::askedOf).orElse("")));
        Items items = new Items(custom, mapping.rating(), branding.accentColour());
        Map<String, Object> tree = new LinkedHashMap<>();
        put(tree, "report.date", DAY.format(date));
        put(tree, "firm.name", branding.firmName());
        if (branding.logo().image() != null) {
            put(tree, "firm.logo", new TemplateImage(branding.logo().image().content(),
                    branding.logo().image().contentType(), branding.logo().image().width(),
                    branding.logo().image().height()));
        }
        put(tree, "position.title", "Chief Financial Officer");
        put(tree, "position.client", "Group Finance (" + clientLabel + ")");
        put(tree, "consultant.name", consultant.name());
        put(tree, "consultant.title", consultant.title());
        put(tree, "consultant.email", consultant.email());
        put(tree, "consultant.phone", consultant.phone());
        put(tree, "candidate.name", "Alex Morgan");
        put(tree, "candidate.currentTitle", "Group Finance Director");
        put(tree, "candidate.currentEmployer", "Harbourline Holdings");
        put(tree, "candidate.location", "Abu Dhabi, United Arab Emirates");
        put(tree, "candidate.contact", "alex.morgan@example.com · +971 50 000 0000");
        put(tree, "candidate.email", "alex.morgan@example.com");
        put(tree, "candidate.phone", "+971 50 000 0000");
        put(tree, "candidate.languages", "English (native), Arabic (fluent)");
        put(tree, "candidate.noticePeriod", "3 months");
        put(tree, "candidate.availableFrom", "January 2027");
        put(tree, "candidate.mobility", "Open to relocating within the region");
        for (ReportTemplateField sensitive : List.of(ReportTemplateField.CANDIDATE_NATIONALITY,
                ReportTemplateField.CANDIDATE_AGE, ReportTemplateField.CANDIDATE_MARITAL_STATUS,
                ReportTemplateField.CANDIDATE_GENDER)) {
            if (saysNotDisclosed(mapping, sensitive)) {
                put(tree, sensitive.value(), NOT_DISCLOSED);
            }
        }
        put(tree, "package.currency", "AED, annual");
        put(tree, "package.current.total", "3,600,000");
        put(tree, "package.current.base", "1,450,000");
        put(tree, "package.current.bonus", "580,000");
        put(tree, "package.current.allowances", "560,000");
        put(tree, "package.current.ltip", "1,010,000");
        put(tree, "package.expected.total", "4,000,000");
        put(tree, "package.expected.base", "1,700,000");
        put(tree, "package.expected.note", "Would move for a group-level role with equity");
        put(tree, "career.employers", List.of(
                items.employer("Harbourline Holdings", "2018 – Present", items.role("Mar 2022 – Present",
                        "Group Finance Director", "Leads finance across four businesses and 120 people.",
                        "Refinanced USD 1.2bn of group debt", "Cut the month-end close from 12 days to 5")),
                items.employer("Cedarway Group", "2013 – 2017", items.role("2013 – 2017", "VP Finance",
                        "Ran planning and treasury for the region.", "Built the region's first treasury desk"))));
        put(tree, "education.schools", List.of(
                items.study("Westbrook Business School", "2015 – 2017", "Executive MBA"),
                items.study("Northfield University", "2003 – 2007", "BSc Accounting")));
        put(tree, "training.items", List.of(items.study("Chartered accountant", "2009", "Professional membership")));
        put(tree, "evaluation.summary", "A group finance director who has run treasury, planning and controls across "
                + "four businesses, and is ready for a group CFO seat.");
        put(tree, "evaluation.brings", List.of("Capital markets depth", "A record of building finance teams",
                "Calm in front of a board"));
        put(tree, "evaluation.workingStyle", "Direct and well prepared; brings people along before deciding.");
        put(tree, "evaluation.motivation", "Wants a seat where finance shapes the strategy, not just reports on it.");
        put(tree, "competencies.rows", COMPETENCIES.stream().map(items::competency).toList());
        TemplateRating rating = mapping.rating();
        if (rating != null && !rating.examples()) {
            for (int row = 0; row < rating.fixedRows().size(); row++) {
                BigDecimal score = new BigDecimal(COMPETENCIES.get(row % COMPETENCIES.size())[2]);
                put(tree, "ratings.r" + (row + 1), levelsOf(score, rating, branding.accentColour(),
                        TemplateFields.builder()).build());
            }
        }
        custom.forEach((tag, asked) -> {
            if (tag.contains(".")) {
                put(tree, tag, asked);
            }
        });
        return fieldsOf(tree);
    }

    /** A score's level in the template's bands: its name, its bar, its symbols, and a flag for its column. */
    static TemplateFieldsBuilder levelsOf(BigDecimal score, TemplateRating rating, String accent,
                                          TemplateFieldsBuilder fields) {
        int level = 1;
        for (BigDecimal from : rating.bands()) {
            if (score.compareTo(from) >= 0) {
                level++;
            }
        }
        int levels = rating.levels().size();
        String named = rating.levels().get(level - 1);
        fields.text("level", named == null || named.isBlank() ? level + " of " + levels : named)
                .text("levelSymbols", "●".repeat(level) + "○".repeat(levels - level))
                .image("levelBar", CompetencyBarPainter.paint(BigDecimal.TEN.multiply(BigDecimal.valueOf(level))
                        .divide(BigDecimal.valueOf(levels), 1, RoundingMode.HALF_UP), accent));
        for (int each = 1; each <= levels; each++) {
            fields.flag("levelIs" + each, each == level);
        }
        return fields;
    }

    private static String askedOf(TemplatePart part) {
        return "[Written by the AI: " + (part.instruction() == null ? part.asks() : part.instruction()) + "]";
    }

    private static boolean saysNotDisclosed(TemplateMapping mapping, ReportTemplateField field) {
        return mapping.parts().stream()
                .anyMatch(part -> part.field() == field && part.ifEmpty() == TemplateIfEmpty.NOT_DISCLOSED);
    }

    @SuppressWarnings("unchecked")
    private static void put(Map<String, Object> tree, String path, @Nullable Object value) {
        if (value == null) {
            return;
        }
        String[] names = path.split("\\.");
        Map<String, Object> at = tree;
        for (int i = 0; i < names.length - 1; i++) {
            at = (Map<String, Object>) at.computeIfAbsent(names[i], name -> new LinkedHashMap<String, Object>());
        }
        at.put(names[names.length - 1], value);
    }

    @SuppressWarnings("unchecked")
    private static TemplateFields fieldsOf(Map<String, Object> tree) {
        TemplateFieldsBuilder fields = TemplateFields.builder();
        tree.forEach((name, value) -> {
            if (value instanceof Map<?, ?> nested) {
                fields.fields(name, fieldsOf((Map<String, Object>) nested));
            } else if (value instanceof String text) {
                fields.text(name, text);
            } else if (value instanceof TemplateImage image) {
                fields.image(name, image);
            } else if (value instanceof TemplateFields built) {
                fields.fields(name, built);
            } else if (value instanceof List<?> list && !list.isEmpty() && list.getFirst() instanceof String) {
                fields.texts(name, (List<String>) list);
            } else if (value instanceof List<?> list) {
                fields.items(name, (List<TemplateFields>) list);
            }
        });
        return fields.build();
    }

    /**
     * Each item of a repeat, carrying what a part written inside a repeat would ask ({@code customReasonForChange}).
     */
    private record Items(Map<String, String> custom, @Nullable TemplateRating rating, String accent) {

        TemplateFields employer(String name, String span, TemplateFields... roles) {
            return withCustom(TemplateFields.builder().text("name", name).text("span", span)
                    .items("roles", List.of(roles)));
        }

        TemplateFields role(String dates, String title, String remit, String... achievements) {
            return withCustom(TemplateFields.builder().text("dates", dates).text("title", title).text("remit", remit)
                    .texts("achievements", List.of(achievements)));
        }

        TemplateFields study(String name, String when, String detail) {
            return withCustom(TemplateFields.builder().text("name", name).text("when", when).text("detail", detail));
        }

        TemplateFields competency(String[] competency) {
            TemplateFieldsBuilder fields = TemplateFields.builder().text("name", competency[0])
                    .text("weight", competency[1]).text("score", competency[2]);
            return withCustom(rating == null ? fields
                    : levelsOf(new BigDecimal(competency[2]), rating, accent, fields));
        }

        private TemplateFields withCustom(TemplateFieldsBuilder fields) {
            custom.forEach((tag, asked) -> {
                if (!tag.contains(".")) {
                    fields.text(tag, asked);
                }
            });
            return fields.build();
        }
    }
}
