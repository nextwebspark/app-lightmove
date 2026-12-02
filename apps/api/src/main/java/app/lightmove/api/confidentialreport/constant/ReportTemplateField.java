package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.jspecify.annotations.Nullable;

/**
 * What a part of an uploaded template can be filled with: the facts Uncava holds on the report, the firm, the position,
 * the consultant and the candidate. The value is the field's key; inside a repeat, its tag is the key's last name,
 * which mustache looks up in the item the repeat is on. A sensitive field is never written or guessed by the AI.
 */
@Getter
@Accessors(fluent = true)
public enum ReportTemplateField implements ApiValueEnum {

    REPORT_DATE("report.date", "Date of the report", TemplateFieldShape.TEXT),
    FIRM_NAME("firm.name", "Firm name", TemplateFieldShape.TEXT),
    FIRM_LOGO("firm.logo", "Firm logo", TemplateFieldShape.IMAGE),
    POSITION_TITLE("position.title", "Position", TemplateFieldShape.TEXT),
    POSITION_CLIENT("position.client", "Client", TemplateFieldShape.TEXT),
    CONSULTANT_NAME("consultant.name", "Consultant's name", TemplateFieldShape.TEXT),
    CONSULTANT_TITLE("consultant.title", "Consultant's title", TemplateFieldShape.TEXT),
    CONSULTANT_EMAIL("consultant.email", "Consultant's email", TemplateFieldShape.TEXT),
    CONSULTANT_PHONE("consultant.phone", "Consultant's phone", TemplateFieldShape.TEXT),

    CANDIDATE_NAME("candidate.name", "Candidate's name", TemplateFieldShape.TEXT),
    CANDIDATE_CURRENT_TITLE("candidate.currentTitle", "Current title", TemplateFieldShape.TEXT),
    CANDIDATE_CURRENT_EMPLOYER("candidate.currentEmployer", "Current employer", TemplateFieldShape.TEXT),
    CANDIDATE_LOCATION("candidate.location", "Location", TemplateFieldShape.TEXT),
    CANDIDATE_CONTACT("candidate.contact", "Contact (personal email and phone)", TemplateFieldShape.TEXT),
    CANDIDATE_EMAIL("candidate.email", "Personal email", TemplateFieldShape.TEXT),
    CANDIDATE_PHONE("candidate.phone", "Phone", TemplateFieldShape.TEXT),
    CANDIDATE_LANGUAGES("candidate.languages", "Languages", TemplateFieldShape.TEXT),
    CANDIDATE_NOTICE_PERIOD("candidate.noticePeriod", "Notice period", TemplateFieldShape.TEXT),
    CANDIDATE_AVAILABLE_FROM("candidate.availableFrom", "Available from", TemplateFieldShape.TEXT),
    CANDIDATE_MOBILITY("candidate.mobility", "Mobility", TemplateFieldShape.TEXT),
    CANDIDATE_PHOTO("candidate.photo", "Photograph", TemplateFieldShape.IMAGE),
    CANDIDATE_NATIONALITY("candidate.nationality", "Nationality", TemplateFieldShape.TEXT, true),
    CANDIDATE_AGE("candidate.age", "Age or year of birth", TemplateFieldShape.TEXT, true),
    CANDIDATE_MARITAL_STATUS("candidate.maritalStatus", "Marital status", TemplateFieldShape.TEXT, true),
    CANDIDATE_GENDER("candidate.gender", "Gender", TemplateFieldShape.TEXT, true),

    PACKAGE_CURRENCY("package.currency", "Package currency", TemplateFieldShape.TEXT),
    PACKAGE_CURRENT_TOTAL("package.current.total", "Current package, total", TemplateFieldShape.TEXT),
    PACKAGE_CURRENT_BASE("package.current.base", "Current base salary", TemplateFieldShape.TEXT),
    PACKAGE_CURRENT_BONUS("package.current.bonus", "Current bonus", TemplateFieldShape.TEXT),
    PACKAGE_CURRENT_ALLOWANCES("package.current.allowances", "Current allowances", TemplateFieldShape.TEXT),
    PACKAGE_CURRENT_LTIP("package.current.ltip", "Current long-term incentive", TemplateFieldShape.TEXT),
    PACKAGE_EXPECTED_TOTAL("package.expected.total", "Expected package, total", TemplateFieldShape.TEXT),
    PACKAGE_EXPECTED_BASE("package.expected.base", "Expected base salary", TemplateFieldShape.TEXT),
    PACKAGE_EXPECTED_NOTE("package.expected.note", "Expectations in their words", TemplateFieldShape.TEXT),

    CAREER("career.employers", "Career, each employer", TemplateFieldShape.REPEAT),
    EMPLOYER_NAME("career.employers.name", "Employer", TemplateFieldShape.TEXT, CAREER),
    EMPLOYER_SPAN("career.employers.span", "Years at the employer", TemplateFieldShape.TEXT, CAREER),
    EMPLOYER_TITLE("career.employers.latestTitle", "Latest title at the employer", TemplateFieldShape.TEXT, CAREER),
    ROLES("career.employers.roles", "Roles at the employer", TemplateFieldShape.REPEAT, CAREER),
    ROLE_TITLE("career.employers.roles.title", "Role title", TemplateFieldShape.TEXT, ROLES),
    ROLE_DATES("career.employers.roles.dates", "Role dates", TemplateFieldShape.TEXT, ROLES),
    ROLE_REMIT("career.employers.roles.remit", "Remit", TemplateFieldShape.TEXT, ROLES),
    ROLE_ACHIEVEMENTS("career.employers.roles.achievements", "Achievements", TemplateFieldShape.LIST, ROLES),

    EDUCATION("education.schools", "Education, each school", TemplateFieldShape.REPEAT),
    SCHOOL_NAME("education.schools.name", "School", TemplateFieldShape.TEXT, EDUCATION),
    SCHOOL_WHEN("education.schools.when", "Years", TemplateFieldShape.TEXT, EDUCATION),
    SCHOOL_DETAIL("education.schools.detail", "Qualification", TemplateFieldShape.TEXT, EDUCATION),
    TRAINING("training.items", "Training and certificates, each", TemplateFieldShape.REPEAT),
    TRAINING_NAME("training.items.name", "Course or certificate", TemplateFieldShape.TEXT, TRAINING),
    TRAINING_WHEN("training.items.when", "Year", TemplateFieldShape.TEXT, TRAINING),
    TRAINING_DETAIL("training.items.detail", "Detail", TemplateFieldShape.TEXT, TRAINING),

    EVALUATION_SUMMARY("evaluation.summary", "Summary", TemplateFieldShape.PROSE),
    EVALUATION_BRINGS("evaluation.brings", "What they bring", TemplateFieldShape.LIST),
    EVALUATION_WORKING_STYLE("evaluation.workingStyle", "Personality and working style", TemplateFieldShape.PROSE),
    EVALUATION_MOTIVATION("evaluation.motivation", "Motivation", TemplateFieldShape.PROSE),

    COMPETENCIES("competencies.rows", "Competencies, each", TemplateFieldShape.REPEAT),
    COMPETENCY_NAME("competencies.rows.name", "Competency", TemplateFieldShape.TEXT, COMPETENCIES),
    COMPETENCY_WEIGHT("competencies.rows.weight", "Weight", TemplateFieldShape.TEXT, COMPETENCIES),
    COMPETENCY_SCORE("competencies.rows.score", "Score out of 10", TemplateFieldShape.TEXT, COMPETENCIES),

    /** A part the template asks for that Uncava holds no field for: the AI writes it to the part's instruction. */
    CUSTOM("custom", "Written by the AI to an instruction", TemplateFieldShape.PROSE);

    private final String value;
    private final String label;
    private final TemplateFieldShape shape;
    private final boolean sensitive;
    private final @Nullable ReportTemplateField repeat;

    ReportTemplateField(String value, String label, TemplateFieldShape shape) {
        this(value, label, shape, false, null);
    }

    ReportTemplateField(String value, String label, TemplateFieldShape shape, boolean sensitive) {
        this(value, label, shape, sensitive, null);
    }

    ReportTemplateField(String value, String label, TemplateFieldShape shape, ReportTemplateField repeat) {
        this(value, label, shape, false, repeat);
    }

    ReportTemplateField(String value, String label, TemplateFieldShape shape, boolean sensitive,
                        @Nullable ReportTemplateField repeat) {
        this.value = value;
        this.label = label;
        this.shape = shape;
        this.sensitive = sensitive;
        this.repeat = repeat;
    }

    /** What the field is called in a tag: its key, or inside its repeat the key's last name. */
    public String tag() {
        return repeat == null ? value : value.substring(repeat.value.length() + 1);
    }

    public static Optional<ReportTemplateField> ofKey(String key) {
        return Arrays.stream(values()).filter(field -> field.value.equals(key)).findFirst();
    }

    /** The field a tag names in the repeat it sits in ({@code null} at the top). */
    public static Optional<ReportTemplateField> ofTag(String tag, @Nullable ReportTemplateField within) {
        return Arrays.stream(values())
                .filter(field -> field.repeat == within && field.tag().equals(tag))
                .findFirst();
    }
}
