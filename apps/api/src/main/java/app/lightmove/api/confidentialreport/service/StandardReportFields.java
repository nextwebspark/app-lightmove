package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.constant.ReportLabel.COMPETENCIES_GROUP_SHARE;
import static app.lightmove.api.confidentialreport.constant.ReportLabel.COMPETENCIES_INTRO;
import static app.lightmove.api.confidentialreport.constant.ReportLabel.NOTICE;
import static app.lightmove.api.confidentialreport.constant.ReportLabel.NOTICE_FOR_CLIENT;
import static app.lightmove.api.confidentialreport.constant.ReportLabel.PACKAGE_ALLOWANCES;
import static app.lightmove.api.confidentialreport.constant.ReportLabel.PACKAGE_ANNUAL;
import static app.lightmove.api.confidentialreport.constant.ReportLabel.PACKAGE_ANNUAL_IN_CURRENCY;
import static app.lightmove.api.confidentialreport.constant.ReportLabel.PACKAGE_BASE;
import static app.lightmove.api.confidentialreport.constant.ReportLabel.PACKAGE_BONUS;
import static app.lightmove.api.confidentialreport.constant.ReportLabel.PACKAGE_LONG_TERM_INCENTIVE;

import app.lightmove.api.confidentialreport.constant.ReportLabel;
import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.ReportBranding;
import app.lightmove.api.confidentialreport.model.ReportCompetencies;
import app.lightmove.api.confidentialreport.model.ReportCompetency;
import app.lightmove.api.confidentialreport.model.ReportCompetencyGroup;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.confidentialreport.model.ReportEmployer;
import app.lightmove.api.confidentialreport.model.ReportEvaluation;
import app.lightmove.api.confidentialreport.model.ReportFact;
import app.lightmove.api.confidentialreport.model.ReportPackage;
import app.lightmove.api.confidentialreport.model.ReportRole;
import app.lightmove.api.confidentialreport.model.ReportStudy;
import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.model.TemplateFieldsBuilder;
import app.lightmove.api.core.storage.model.EncodedImage;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.util.StringUtils;

/**
 * A report worded as the Standard template prints it: figures grouped in thousands, dates spelled out, the cover's
 * notice and the consultant's lines put together, every part left out that has nothing in it. Its labels are
 * {@link ReportLabel}s, as Platform → Wording has them now.
 */
final class StandardReportFields {

    private static final Locale ENGLISH = Locale.UK;
    private static final DateTimeFormatter REPORT_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", ENGLISH);
    private static final String SEPARATOR = " · ";

    private StandardReportFields() {
    }

    static TemplateFields of(ConfidentialReport report, ReportBranding branding, ReportLabels labels) {
        return TemplateFields.builder()
                .fields("report", TemplateFields.builder()
                        .text("date", REPORT_DATE.format(report.date()))
                        .text("notice", noticeOf(report, labels))
                        .flag("creditLine", branding.creditLine())
                        .build())
                .fields("firm", firmOf(branding))
                .fields("position", TemplateFields.builder()
                        .text("title", report.position().title())
                        .text("clientLabel", report.position().clientLabel())
                        .text("clientName", report.position().clientName())
                        .build())
                .fields("consultant", consultantOf(report.consultant(), branding.firmName()))
                .fields("candidate", candidateOf(report))
                .fields("details", detailsOf(report.details(), labels))
                .fields("package", packageOf(report.pay(), labels))
                .fields("career", careerOf(report.career()))
                .fields("education", educationOf(report.education(), report.training()))
                .fields("evaluation", evaluationOf(report.evaluation()))
                .fields("competencies", competenciesOf(report.competencies(), branding.accentColour(), labels))
                .build();
    }

    private static String noticeOf(ConfidentialReport report, ReportLabels labels) {
        String client = report.position().clientName();
        return client == null || client.isBlank()
                ? labels.text(NOTICE, Map.of("positionTitle", report.position().title()))
                : labels.text(NOTICE_FOR_CLIENT, Map.of("clientName", client, "positionTitle", report.position().title()));
    }

    private static TemplateFields firmOf(ReportBranding branding) {
        TemplateFieldsBuilder firm = TemplateFields.builder().text("name", branding.firmName());
        EncodedImage picture = branding.logo().image();
        return switch (branding.logo().kind()) {
            case PRINT -> firm.image("printLogo", ReportImages.templateImageOf(picture)).build();
            case WORKSPACE -> firm.image("squareLogo", ReportImages.templateImageOf(picture)).build();
            case NONE -> firm.flag("wordmark", true).build();
        };
    }

    private static TemplateFields consultantOf(ReportConsultant consultant, String firmName) {
        String titleLine = joined(", ", consultant.title(), firmName);
        return TemplateFields.builder()
                .text("name", consultant.name())
                .text("titleLine", titleLine)
                .text("contactLine", joined(SEPARATOR, consultant.email(), consultant.phone()))
                .build();
    }

    private static TemplateFields detailsOf(List<ReportFact> details, ReportLabels labels) {
        List<TemplateFields> rows = details.stream()
                .filter(fact -> StringUtils.hasText(fact.value()))
                .map(fact -> TemplateFields.builder()
                        .text("label", labels.text(ReportLabel.detailOf(fact.field())))
                        .text("value", fact.value())
                        .build())
                .toList();
        return TemplateFields.builder().items("rows", rows).build();
    }

    private static TemplateFields packageOf(ReportPackage pay, ReportLabels labels) {
        if (pay == null || (!pay.holdsCurrent() && !pay.holdsExpected())) {
            return null;
        }
        TemplateFieldsBuilder fields = TemplateFields.builder()
                .text("currency", StringUtils.hasText(pay.currency())
                        ? labels.text(PACKAGE_ANNUAL_IN_CURRENCY, Map.of("currency", pay.currency()))
                        : labels.text(PACKAGE_ANNUAL))
                .text("note", pay.note());
        if (pay.holdsCurrent()) {
            List<TemplateFields> lines = new ArrayList<>();
            addLine(lines, labels.text(PACKAGE_BASE), pay.baseSalary());
            addLine(lines, labels.text(PACKAGE_BONUS), pay.bonus());
            addLine(lines, labels.text(PACKAGE_ALLOWANCES), pay.allowances());
            addLine(lines, labels.text(PACKAGE_LONG_TERM_INCENTIVE), pay.longTermIncentive());
            fields.fields("current", TemplateFields.builder().items("lines", lines)
                    .text("total", figure(pay.currentTotal())).build());
        }
        if (pay.holdsExpected()) {
            List<TemplateFields> lines = new ArrayList<>();
            addLine(lines, labels.text(PACKAGE_BASE), pay.expectedBaseSalary());
            fields.fields("expected", TemplateFields.builder()
                    .textOrEmpty("total", pay.expectedTotalPackage() == null ? null : figure(pay.expectedTotalPackage()))
                    .items("lines", lines)
                    .build());
        }
        return fields.build();
    }

    private static void addLine(List<TemplateFields> lines, String label, Long amount) {
        if (amount != null) {
            lines.add(TemplateFields.builder().text("label", label).text("value", figure(amount)).build());
        }
    }

    private static TemplateFields careerOf(List<ReportEmployer> career) {
        List<TemplateFields> employers = career.stream().map(employer -> TemplateFields.builder()
                .text("name", employer.name())
                .textOrEmpty("span", employer.span())
                .items("roles", employer.roles().stream().map(StandardReportFields::roleOf).toList())
                .build()).toList();
        return TemplateFields.builder().items("employers", employers).build();
    }

    private static TemplateFields roleOf(ReportRole role) {
        return TemplateFields.builder()
                .textOrEmpty("dates", role.dates())
                .textOrEmpty("title", role.title())
                .text("remit", role.remit())
                .texts("bullets", role.achievements())
                .build();
    }

    private static TemplateFields educationOf(List<ReportStudy> education, List<ReportStudy> training) {
        return TemplateFields.builder()
                .items("schools", studiesOf(education))
                .fields("training", TemplateFields.builder().items("items", studiesOf(training)).build())
                .build();
    }

    private static List<TemplateFields> studiesOf(List<ReportStudy> studies) {
        return studies.stream().filter(study -> StringUtils.hasText(study.name())).map(study -> TemplateFields.builder()
                .textOrEmpty("when", study.when())
                .text("name", study.name())
                .text("detail", study.detail())
                .build()).toList();
    }

    private static TemplateFields evaluationOf(ReportEvaluation evaluation) {
        if (evaluation == null) {
            return null;
        }
        return TemplateFields.builder()
                .fields("summary", TemplateFields.builder().texts("paragraphs", evaluation.summary()).build())
                .fields("brings", TemplateFields.builder().texts("items", evaluation.brings()).build())
                .fields("style", TemplateFields.builder().texts("paragraphs", evaluation.workingStyle()).build())
                .fields("motivation", TemplateFields.builder().texts("paragraphs", evaluation.motivation()).build())
                .build();
    }

    private static TemplateFields competenciesOf(ReportCompetencies competencies, String accentColour,
                                                 ReportLabels labels) {
        if (competencies == null || competencies.groups().stream().allMatch(group -> group.competencies().isEmpty())) {
            return null;
        }
        List<TemplateFields> groups = competencies.groups().stream()
                .filter(group -> !group.competencies().isEmpty())
                .map(group -> groupOf(group, accentColour, labels))
                .toList();
        return TemplateFields.builder()
                .text("intro", labels.text(COMPETENCIES_INTRO))
                .text("overall", oneDecimal(competencies.overall()))
                .items("groups", groups)
                .build();
    }

    private static TemplateFields groupOf(ReportCompetencyGroup group, String accentColour, ReportLabels labels) {
        return TemplateFields.builder()
                .text("label", group.label())
                .text("share", labels.text(COMPETENCIES_GROUP_SHARE,
                        Map.of("share", Integer.toString(group.sharePercent()))))
                .text("points", oneDecimal(group.points()))
                .text("max", Integer.toString(group.sharePercent()))
                .items("rows", group.competencies().stream().map(competency -> competencyOf(competency, accentColour))
                        .toList())
                .build();
    }

    private static TemplateFields competencyOf(ReportCompetency competency, String accentColour) {
        return TemplateFields.builder()
                .text("name", competency.name())
                .text("weight", competency.weightPercent() + "%")
                .text("score", competency.score() == null ? "—" : competency.score().stripTrailingZeros().toPlainString())
                .image("bar", CompetencyBarPainter.paint(competency.score() == null ? BigDecimal.ZERO : competency.score(),
                        accentColour))
                .build();
    }

    private static TemplateFields candidateOf(ConfidentialReport report) {
        TemplateFieldsBuilder candidate = TemplateFields.builder().text("name", report.candidateName());
        if (report.photo() != null) {
            candidate.image("photo", ReportImages.templateImageOf(report.photo()));
        }
        return candidate.build();
    }

    private static String figure(long amount) {
        return NumberFormat.getIntegerInstance(ENGLISH).format(amount);
    }

    private static String oneDecimal(BigDecimal value) {
        return value.setScale(1, RoundingMode.HALF_UP).toPlainString();
    }

    private static String joined(String separator, String... parts) {
        String joined = Stream.of(parts).filter(StringUtils::hasText).collect(Collectors.joining(separator));
        return joined.isEmpty() ? null : joined;
    }
}
