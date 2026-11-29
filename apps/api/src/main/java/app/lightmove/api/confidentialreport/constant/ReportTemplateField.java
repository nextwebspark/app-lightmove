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

    REPORT_DATE("report.date", "Date of the report", FieldShape.TEXT),
    FIRM_NAME("firm.name", "Firm name", FieldShape.TEXT),
    FIRM_LOGO("firm.logo", "Firm logo", FieldShape.IMAGE),
    POSITION_TITLE("position.title", "Position", FieldShape.TEXT),
    POSITION_CLIENT("position.client", "Client", FieldShape.TEXT),
    CONSULTANT_NAME("consultant.name", "Consultant's name", FieldShape.TEXT),
    CONSULTANT_TITLE("consultant.title", "Consultant's title", FieldShape.TEXT),
    CONSULTANT_EMAIL("consultant.email", "Consultant's email", FieldShape.TEXT),
    CONSULTANT_PHONE("consultant.phone", "Consultant's phone", FieldShape.TEXT),

    CANDIDATE_NAME("candidate.name", "Candidate's name", FieldShape.TEXT),
    CANDIDATE_CURRENT_TITLE("candidate.currentTitle", "Current title", FieldShape.TEXT),
    CANDIDATE_CURRENT_EMPLOYER("candidate.currentEmployer", "Current employer", FieldShape.TEXT),
    CANDIDATE_LOCATION("candidate.location", "Location", FieldShape.TEXT),
    CANDIDATE_CONTACT("candidate.contact", "Contact (personal email and phone)", FieldShape.TEXT),
    CANDIDATE_EMAIL("candidate.email", "Personal email", FieldShape.TEXT),
    CANDIDATE_PHONE("candidate.phone", "Phone", FieldShape.TEXT),
    CANDIDATE_LANGUAGES("candidate.languages", "Languages", FieldShape.TEXT),
    CANDIDATE_NOTICE_PERIOD("candidate.noticePeriod", "Notice period", FieldShape.TEXT),
    CANDIDATE_AVAILABLE_FROM("candidate.availableFrom", "Available from", FieldShape.TEXT),
    CANDIDATE_MOBILITY("candidate.mobility", "Mobility", FieldShape.TEXT),
    CANDIDATE_PHOTO("candidate.photo", "Photograph", FieldShape.IMAGE),
    CANDIDATE_NATIONALITY("candidate.nationality", "Nationality", FieldShape.TEXT, true),
    CANDIDATE_AGE("candidate.age", "Age or year of birth", FieldShape.TEXT, true),
    CANDIDATE_MARITAL_STATUS("candidate.maritalStatus", "Marital status", FieldShape.TEXT, true),
    CANDIDATE_GENDER("candidate.gender", "Gender", FieldShape.TEXT, true),

    PACKAGE_CURRENCY("package.currency", "Package currency", FieldShape.TEXT),
    PACKAGE_CURRENT_TOTAL("package.current.total", "Current package, total", FieldShape.TEXT),
    PACKAGE_CURRENT_BASE("package.current.base", "Current base salary", FieldShape.TEXT),
    PACKAGE_CURRENT_BONUS("package.current.bonus", "Current bonus", FieldShape.TEXT),
    PACKAGE_CURRENT_ALLOWANCES("package.current.allowances", "Current allowances", FieldShape.TEXT),
    PACKAGE_CURRENT_LTIP("package.current.ltip", "Current long-term incentive", FieldShape.TEXT),
    PACKAGE_EXPECTED_TOTAL("package.expected.total", "Expected package, total", FieldShape.TEXT),
    PACKAGE_EXPECTED_BASE("package.expected.base", "Expected base salary", FieldShape.TEXT),
    PACKAGE_EXPECTED_NOTE("package.expected.note", "Expectations in their words", FieldShape.TEXT),

    CAREER("career.employers", "Career, each employer", FieldShape.REPEAT),
    EMPLOYER_NAME("career.employers.name", "Employer", FieldShape.TEXT, CAREER),
    EMPLOYER_SPAN("career.employers.span", "Years at the employer", FieldShape.TEXT, CAREER),
    ROLES("career.employers.roles", "Roles at the employer", FieldShape.REPEAT, CAREER),
    ROLE_TITLE("career.employers.roles.title", "Role title", FieldShape.TEXT, ROLES),
    ROLE_DATES("career.employers.roles.dates", "Role dates", FieldShape.TEXT, ROLES),
    ROLE_REMIT("career.employers.roles.remit", "Remit", FieldShape.TEXT, ROLES),
    ROLE_ACHIEVEMENTS("career.employers.roles.achievements", "Achievements", FieldShape.LIST, ROLES),

    EDUCATION("education.schools", "Education, each school", FieldShape.REPEAT),
    SCHOOL_NAME("education.schools.name", "School", FieldShape.TEXT, EDUCATION),
    SCHOOL_WHEN("education.schools.when", "Years", FieldShape.TEXT, EDUCATION),
    SCHOOL_DETAIL("education.schools.detail", "Qualification", FieldShape.TEXT, EDUCATION),
    TRAINING("training.items", "Training and certificates, each", FieldShape.REPEAT),
    TRAINING_NAME("training.items.name", "Course or certificate", FieldShape.TEXT, TRAINING),
    TRAINING_WHEN("training.items.when", "Year", FieldShape.TEXT, TRAINING),
    TRAINING_DETAIL("training.items.detail", "Detail", FieldShape.TEXT, TRAINING),

    EVALUATION_SUMMARY("evaluation.summary", "Summary", FieldShape.PROSE),
    EVALUATION_BRINGS("evaluation.brings", "What they bring", FieldShape.LIST),
    EVALUATION_WORKING_STYLE("evaluation.workingStyle", "Personality and working style", FieldShape.PROSE),
    EVALUATION_MOTIVATION("evaluation.motivation", "Motivation", FieldShape.PROSE),

    COMPETENCIES("competencies.rows", "Competencies, each", FieldShape.REPEAT),
    COMPETENCY_NAME("competencies.rows.name", "Competency", FieldShape.TEXT, COMPETENCIES),
    COMPETENCY_WEIGHT("competencies.rows.weight", "Weight", FieldShape.TEXT, COMPETENCIES),
    COMPETENCY_SCORE("competencies.rows.score", "Score out of 10", FieldShape.TEXT, COMPETENCIES),

    /** A part the template asks for that Uncava holds no field for: the AI writes it to the part's instruction. */
    CUSTOM("custom", "Written by the AI to an instruction", FieldShape.PROSE);

    private final String value;
    private final String label;
    private final FieldShape shape;
    private final boolean sensitive;
    private final @Nullable ReportTemplateField repeat;

    ReportTemplateField(String value, String label, FieldShape shape) {
        this(value, label, shape, false, null);
    }

    ReportTemplateField(String value, String label, FieldShape shape, boolean sensitive) {
        this(value, label, shape, sensitive, null);
    }

    ReportTemplateField(String value, String label, FieldShape shape, ReportTemplateField repeat) {
        this(value, label, shape, false, repeat);
    }

    ReportTemplateField(String value, String label, FieldShape shape, boolean sensitive,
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

    /** What a field holds, and so the kinds of part it can fill. */
    public enum FieldShape {
        TEXT,
        PROSE,
        LIST,
        REPEAT,
        IMAGE
    }
}
