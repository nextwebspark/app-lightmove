package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.constant.ReportTemplateField.CANDIDATE_AVAILABLE_FROM;
import static app.lightmove.api.confidentialreport.constant.ReportTemplateField.CANDIDATE_CONTACT;
import static app.lightmove.api.confidentialreport.constant.ReportTemplateField.CANDIDATE_LANGUAGES;
import static app.lightmove.api.confidentialreport.constant.ReportTemplateField.CANDIDATE_LOCATION;
import static app.lightmove.api.confidentialreport.constant.ReportTemplateField.CANDIDATE_MOBILITY;
import static app.lightmove.api.confidentialreport.constant.ReportTemplateField.CANDIDATE_NOTICE_PERIOD;

import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.ReportAccent;
import app.lightmove.api.confidentialreport.constant.ReportLabel;
import app.lightmove.api.confidentialreport.constant.ReportLogoKind;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.ReportBranding;
import app.lightmove.api.confidentialreport.model.ReportCompetency;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.confidentialreport.model.ReportEmployer;
import app.lightmove.api.confidentialreport.model.ReportFact;
import app.lightmove.api.confidentialreport.model.ReportPackage;
import app.lightmove.api.confidentialreport.model.ReportRole;
import app.lightmove.api.confidentialreport.model.ReportStudy;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.model.TemplateFieldsBuilder;
import app.lightmove.api.core.docx.model.TemplateImage;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * A report laid out under an uploaded template's catalogue paths: a created one, or for a preview Standard's fictional
 * candidate with each custom part shown as what the AI would be asked. A sensitive value is the record's, or "Not
 * disclosed" where the template says so.
 */
final class TemplateReportFields {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
    private static final String CONTACT_SEPARATOR = "·";
    private static final ReportBranding PROBE_BRANDING = new ReportBranding("Firm",
            SampleConfidentialReport.logoOf(ReportLogoKind.PRINT), ReportAccent.DEFAULT, false);
    private static final ReportConsultant PROBE_CONSULTANT = new ReportConsultant("Consultant", "Partner",
            "consultant@example.com", "+971 4 000 0000");

    private TemplateReportFields() {
    }

    /** Every field filled, every repeat with items: what a tagged copy is test-drawn with before it is kept. */
    static TemplateFields probe(TemplateMapping mapping, Map<String, String> customTags) {
        return sample(mapping, customTags, probeReport(), PROBE_BRANDING, ReportLabels.shipped());
    }

    static ConfidentialReport probeReport() {
        return SampleConfidentialReport.of(LocalDate.of(2026, 1, 1), "Client", PROBE_CONSULTANT);
    }

    /** The fictional report, each custom part ({@code customTags}: part id → tag) saying what it would be asked. */
    static TemplateFields sample(TemplateMapping mapping, Map<String, String> customTags, ConfidentialReport report,
                                 ReportBranding branding, ReportLabels labels) {
        Map<String, String> asked = new LinkedHashMap<>();
        customTags.forEach((partId, tag) -> asked.put(tag, mapping.parts().stream()
                .filter(part -> part.id().equals(partId)).findFirst().map(TemplateReportFields::askedOf).orElse("")));
        return fieldsOf(mapping, report, branding, labels, asked);
    }

    /** A created report, each custom part what its draft wrote for it. */
    static TemplateFields of(TemplateMapping mapping, ConfidentialReport report, ReportBranding branding,
                             ReportLabels labels) {
        return fieldsOf(mapping, report, branding, labels, null);
    }

    /** {@code asked} null for a created report: its written parts are the report's own, item by item. */
    private static TemplateFields fieldsOf(TemplateMapping mapping, ConfidentialReport report, ReportBranding branding,
                                           ReportLabels labels, @Nullable Map<String, String> asked) {
        Map<String, String> custom = asked == null ? report.written() : asked;
        Items items = new Items(asked, mapping.rating(), branding.accentColour());
        Map<String, Object> tree = new LinkedHashMap<>();
        put(tree, ReportTemplateField.REPORT_DATE, DAY.format(report.date()));
        put(tree, ReportTemplateField.FIRM_NAME, branding.firmName());
        if (branding.logo().image() != null) {
            put(tree, ReportTemplateField.FIRM_LOGO, ReportImages.templateImageOf(branding.logo().image()));
        }
        put(tree, ReportTemplateField.POSITION_TITLE, report.position().title());
        put(tree, ReportTemplateField.POSITION_CLIENT, report.position().clientName());
        put(tree, ReportTemplateField.CONSULTANT_NAME, report.consultant().name());
        put(tree, ReportTemplateField.CONSULTANT_TITLE, report.consultant().title());
        put(tree, ReportTemplateField.CONSULTANT_EMAIL, report.consultant().email());
        put(tree, ReportTemplateField.CONSULTANT_PHONE, report.consultant().phone());
        put(tree, ReportTemplateField.CANDIDATE_NAME, report.candidateName());
        if (report.photo() != null) {
            put(tree, ReportTemplateField.CANDIDATE_PHOTO, ReportImages.templateImageOf(report.photo()));
        }
        Optional<ReportEmployer> current = report.career().stream().findFirst();
        put(tree, ReportTemplateField.CANDIDATE_CURRENT_EMPLOYER, current.map(ReportEmployer::name).orElse(null));
        put(tree, ReportTemplateField.CANDIDATE_CURRENT_TITLE, current.flatMap(employer -> employer.roles().stream()
                .findFirst()).map(ReportRole::title).orElse(null));
        put(tree, CANDIDATE_LOCATION, factOf(report, DraftFieldKey.LOCATION));
        put(tree, CANDIDATE_LANGUAGES, factOf(report, DraftFieldKey.LANGUAGES));
        put(tree, CANDIDATE_NOTICE_PERIOD, factOf(report, DraftFieldKey.NOTICE_PERIOD));
        put(tree, CANDIDATE_AVAILABLE_FROM, factOf(report, DraftFieldKey.AVAILABLE_FROM));
        put(tree, CANDIDATE_MOBILITY, factOf(report, DraftFieldKey.MOBILITY));
        String contact = factOf(report, DraftFieldKey.CONTACT);
        put(tree, CANDIDATE_CONTACT, contact);
        put(tree, ReportTemplateField.CANDIDATE_EMAIL, emailIn(contact));
        put(tree, ReportTemplateField.CANDIDATE_PHONE, phoneIn(contact));
        put(tree, ReportTemplateField.CANDIDATE_NATIONALITY, asked == null ? factOf(report, DraftFieldKey.NATIONALITY) : null);
        for (ReportTemplateField sensitive : ReportTemplateField.values()) {
            if (sensitive.sensitive() && saysNotDisclosed(mapping, sensitive) && !holds(tree, sensitive)) {
                put(tree, sensitive, labels.text(ReportLabel.NOT_DISCLOSED));
            }
        }
        if (report.pay() != null) {
            packageOf(tree, report.pay());
        }
        put(tree, ReportTemplateField.CAREER, report.career().stream().map(items::employer).toList());
        put(tree, ReportTemplateField.EDUCATION, report.education().stream().map(items::study).toList());
        put(tree, ReportTemplateField.TRAINING, report.training().stream().map(items::study).toList());
        put(tree, ReportTemplateField.EVALUATION_SUMMARY, String.join(" ", report.evaluation().summary()));
        put(tree, ReportTemplateField.EVALUATION_BRINGS, report.evaluation().brings());
        put(tree, ReportTemplateField.EVALUATION_WORKING_STYLE, String.join(" ", report.evaluation().workingStyle()));
        put(tree, ReportTemplateField.EVALUATION_MOTIVATION, String.join(" ", report.evaluation().motivation()));
        List<ReportCompetency> competencies = report.competencies() == null ? List.of()
                : report.competencies().groups().stream().flatMap(group -> group.competencies().stream()).toList();
        put(tree, ReportTemplateField.COMPETENCIES, competencies.stream().map(items::competency).toList());
        TemplateRating rating = mapping.rating();
        if (rating != null && !rating.examples() && !competencies.isEmpty()) {
            for (int row = 0; row < rating.rowNames().size(); row++) {
                ReportCompetency scored = asked != null ? competencies.get(row % competencies.size())
                        : sameNamed(competencies, rating.rowNames().get(row));
                if (scored != null && scored.score() != null) {
                    put(tree, "ratings.r" + (row + 1), RatingLevelFields.levelsOf(scored.score(), rating,
                            branding.accentColour(), TemplateFields.builder()).build());
                }
            }
        }
        custom.forEach((tag, text) -> {
            if (tag.contains(".")) {
                put(tree, tag, text);
            }
        });
        return fieldsOf(tree);
    }

    private static void packageOf(Map<String, Object> tree, ReportPackage pay) {
        put(tree, ReportTemplateField.PACKAGE_CURRENCY, pay.currency());
        put(tree, ReportTemplateField.PACKAGE_CURRENT_TOTAL, pay.holdsCurrent() ? figure(pay.currentTotal()) : null);
        put(tree, ReportTemplateField.PACKAGE_CURRENT_BASE, figure(pay.baseSalary()));
        put(tree, ReportTemplateField.PACKAGE_CURRENT_BONUS, figure(pay.bonus()));
        put(tree, ReportTemplateField.PACKAGE_CURRENT_ALLOWANCES, figure(pay.allowances()));
        put(tree, ReportTemplateField.PACKAGE_CURRENT_LTIP, figure(pay.longTermIncentive()));
        put(tree, ReportTemplateField.PACKAGE_EXPECTED_TOTAL, figure(pay.expectedTotalPackage()));
        put(tree, ReportTemplateField.PACKAGE_EXPECTED_BASE, figure(pay.expectedBaseSalary()));
        put(tree, ReportTemplateField.PACKAGE_EXPECTED_NOTE, pay.note());
    }

    /** A framework's row takes the score of the scorecard criterion of its name; none, and the row asks for one. */
    private static @Nullable ReportCompetency sameNamed(List<ReportCompetency> competencies, String row) {
        String name = row.strip();
        return competencies.stream().filter(each -> each.name() != null && each.name().strip().equalsIgnoreCase(name))
                .findFirst().orElse(null);
    }

    @SuppressWarnings("unchecked")
    /**
     * The email in a contact line, told from the phone by its shape: the line skips the one a person lacks, and a
     * researcher may have typed it in either order, so its first piece can be a phone.
     */
    static @Nullable String emailIn(@Nullable String contact) {
        return contactPieces(contact).stream().filter(piece -> piece.contains("@")).findFirst().orElse(null);
    }

    static @Nullable String phoneIn(@Nullable String contact) {
        return contactPieces(contact).stream().filter(piece -> !piece.contains("@") && piece.matches(".*\\d.*"))
                .findFirst().orElse(null);
    }

    private static List<String> contactPieces(@Nullable String contact) {
        return contact == null ? List.of() : Arrays.stream(contact.split(CONTACT_SEPARATOR))
                .map(String::strip).filter(piece -> !piece.isEmpty()).toList();
    }

    private static boolean holds(Map<String, Object> tree, ReportTemplateField field) {
        String[] names = field.value().split("\\.");
        Object at = tree;
        for (String name : names) {
            if (!(at instanceof Map<?, ?> map) || !map.containsKey(name)) {
                return false;
            }
            at = ((Map<String, Object>) map).get(name);
        }
        return true;
    }

    private static @Nullable String factOf(ConfidentialReport report, DraftFieldKey field) {
        return report.details().stream().filter(fact -> fact.field() == field).findFirst()
                .map(ReportFact::value).orElse(null);
    }

    private static @Nullable String figure(@Nullable Long amount) {
        return amount == null ? null : NumberFormat.getIntegerInstance(Locale.ENGLISH).format(amount);
    }

    private static String askedOf(TemplatePart part) {
        return "[Written by the AI: " + (part.instruction() == null ? part.asks() : part.instruction()) + "]";
    }

    private static boolean saysNotDisclosed(TemplateMapping mapping, ReportTemplateField field) {
        return mapping.parts().stream()
                .anyMatch(part -> part.field() == field && part.ifEmpty() == TemplateIfEmpty.NOT_DISCLOSED);
    }

    private static void put(Map<String, Object> tree, ReportTemplateField field, @Nullable Object value) {
        put(tree, field.value(), value);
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
     * Each item of a repeat with its custom parts ({@code customReasonForChange}): what it would be asked, for a
     * preview ({@code asked}), or what the report wrote for that item.
     */
    private record Items(@Nullable Map<String, String> asked, @Nullable TemplateRating rating, String accent) {

        TemplateFields employer(ReportEmployer employer) {
            return withCustom(employer.written(), TemplateFields.builder()
                    .text(ReportTemplateField.EMPLOYER_NAME.tag(), employer.name())
                    .text(ReportTemplateField.EMPLOYER_SPAN.tag(), employer.span())
                    .text(ReportTemplateField.EMPLOYER_TITLE.tag(), employer.roles().stream().findFirst()
                            .map(ReportRole::title).orElse(null))
                    .items(ReportTemplateField.ROLES.tag(), employer.roles().stream().map(this::role).toList()));
        }

        TemplateFields role(ReportRole role) {
            return withCustom(role.written(), TemplateFields.builder()
                    .text(ReportTemplateField.ROLE_DATES.tag(), role.dates())
                    .text(ReportTemplateField.ROLE_TITLE.tag(), role.title())
                    .text(ReportTemplateField.ROLE_REMIT.tag(), role.remit())
                    .texts(ReportTemplateField.ROLE_ACHIEVEMENTS.tag(), role.achievements()));
        }

        TemplateFields study(ReportStudy study) {
            return withCustom(study.written(), TemplateFields.builder()
                    .text(ReportTemplateField.SCHOOL_NAME.tag(), study.name())
                    .text(ReportTemplateField.SCHOOL_WHEN.tag(), study.when())
                    .text(ReportTemplateField.SCHOOL_DETAIL.tag(), study.detail()));
        }

        TemplateFields competency(ReportCompetency competency) {
            TemplateFieldsBuilder fields = TemplateFields.builder()
                    .text(ReportTemplateField.COMPETENCY_NAME.tag(), competency.name())
                    .text(ReportTemplateField.COMPETENCY_WEIGHT.tag(), competency.weightPercent() + "%")
                    .text(ReportTemplateField.COMPETENCY_SCORE.tag(), competency.score() == null ? "—"
                            : competency.score().stripTrailingZeros().toPlainString());
            return withCustom(Map.of(), rating == null || competency.score() == null ? fields
                    : RatingLevelFields.levelsOf(competency.score(), rating, accent, fields));
        }

        private TemplateFields withCustom(Map<String, String> written, TemplateFieldsBuilder fields) {
            (asked == null ? written : asked).forEach((tag, text) -> {
                if (!tag.contains(".")) {
                    fields.text(tag, text);
                }
            });
            return fields.build();
        }
    }
}
