package app.lightmove.api.confidentialreport.constant;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.SequencedMap;

/**
 * Every label and line of a confidential report a super admin may reword in Platform → Wording, with the text this
 * release ships; {@code wording/report.catalogue.json} is written from it. A label {@code inStandardTemplate} is a
 * whole run of the Standard template, reworded where the template is drawn; the rest are filled in by code, into a
 * template tagged as Standard is (an upload too), and "Not disclosed" into an uploaded template's sensitive fields.
 */
public enum ReportLabel {

    COVER_TITLE("reports.cover.title", "Cover", "Confidential report", true, MaxLength.HEADING),
    COVER_CANDIDATE_FOR("reports.cover.candidateFor", "Cover", "Candidate for {positionTitle}", true,
            MaxLength.HEADING),
    DETAILS_HEADING("reports.details.heading", "Candidate details", "Candidate details", true, MaxLength.HEADING),
    DETAIL_CURRENT_ROLE("reports.details.currentRole", "Candidate details", "Current role", false, MaxLength.LABEL),
    DETAIL_LOCATION("reports.details.location", "Candidate details", "Location", false, MaxLength.LABEL),
    DETAIL_NATIONALITY("reports.details.nationality", "Candidate details", "Nationality", false, MaxLength.LABEL),
    DETAIL_LANGUAGES("reports.details.languages", "Candidate details", "Languages", false, MaxLength.LABEL),
    DETAIL_CONTACT("reports.details.contact", "Candidate details", "Contact", false, MaxLength.LABEL),
    DETAIL_NOTICE_PERIOD("reports.details.noticePeriod", "Candidate details", "Notice period", false, MaxLength.LABEL),
    DETAIL_AVAILABLE_FROM("reports.details.availableFrom", "Candidate details", "Available from", false,
            MaxLength.LABEL),
    DETAIL_MOBILITY("reports.details.mobility", "Candidate details", "Mobility", false, MaxLength.LABEL),
    NOT_DISCLOSED("reports.uploaded.notDisclosed", "Uploaded templates", "Not disclosed", false, MaxLength.LABEL),
    PACKAGE_HEADING("reports.package.heading", "Package", "Package", true, MaxLength.HEADING),
    PACKAGE_CURRENT("reports.package.current", "Package", "Current", true, MaxLength.LABEL),
    PACKAGE_EXPECTED("reports.package.expected", "Package", "Expected", true, MaxLength.LABEL),
    PACKAGE_TOTAL("reports.package.total", "Package", "Total", true, MaxLength.LABEL),
    PACKAGE_TOTAL_PACKAGE("reports.package.totalPackage", "Package", "total package", true, MaxLength.LABEL),
    PACKAGE_ANNUAL_IN_CURRENCY("reports.package.annualInCurrency", "Package", "{currency}, annual", false,
            MaxLength.LABEL),
    PACKAGE_ANNUAL("reports.package.annual", "Package", "annual", false, MaxLength.LABEL),
    PACKAGE_BASE("reports.package.base", "Package", "Base", false, MaxLength.LABEL),
    PACKAGE_BONUS("reports.package.bonus", "Package", "Bonus", false, MaxLength.LABEL),
    PACKAGE_ALLOWANCES("reports.package.allowances", "Package", "Allowances", false, MaxLength.LABEL),
    PACKAGE_LONG_TERM_INCENTIVE("reports.package.longTermIncentive", "Package", "LTIP", false, MaxLength.LABEL),
    CAREER_HEADING("reports.career.heading", "Career", "Career summary", true, MaxLength.HEADING),
    EDUCATION_HEADING("reports.education.heading", "Education", "Education and training", true, MaxLength.HEADING),
    TRAINING_HEADING("reports.education.trainingHeading", "Education", "Training and certificates", true,
            MaxLength.HEADING),
    EVALUATION_HEADING("reports.evaluation.heading", "Evaluation", "Evaluation", true, MaxLength.HEADING),
    EVALUATION_SUMMARY("reports.evaluation.summary", "Evaluation", "Summary", true, MaxLength.HEADING),
    EVALUATION_BRINGS("reports.evaluation.brings", "Evaluation", "What the candidate brings", true, MaxLength.HEADING),
    EVALUATION_WORKING_STYLE("reports.evaluation.workingStyle", "Evaluation", "Personality and working style", true,
            MaxLength.HEADING),
    EVALUATION_MOTIVATION("reports.evaluation.motivation", "Evaluation", "Motivation", true, MaxLength.HEADING),
    COMPETENCIES_HEADING("reports.competencies.heading", "Competencies", "Competency assessment", true,
            MaxLength.HEADING),
    COMPETENCIES_INTRO("reports.competencies.intro", "Competencies",
            "Scored out of 10 against the competencies in the position's brief, weighted as agreed for this "
                + "appointment.", false, MaxLength.SENTENCE),
    COMPETENCIES_OVERALL("reports.competencies.overallScore", "Competencies", "Overall score", true, MaxLength.LABEL),
    COMPETENCIES_GROUP_SHARE("reports.competencies.groupShare", "Competencies", "{share}% of the overall score",
            false, MaxLength.HEADING),
    CONSULTANT_HEADING("reports.consultant.heading", "Consultant", "Consultant contact", true, MaxLength.HEADING),
    PAGE_CONFIDENTIAL("reports.page.confidential", "Header and footer", "Confidential", true, MaxLength.LABEL),
    PAGE_RUNNING_FOOTER("reports.page.runningFooter", "Header and footer",
            "{candidateName} · {positionTitle} · Confidential", true, MaxLength.HEADING),
    PAGE_DATE("reports.page.date", "Header and footer", "Date", true, MaxLength.LABEL),
    PAGE_PREPARED_BY("reports.page.preparedBy", "Header and footer", "Prepared by", true, MaxLength.LABEL),
    NOTICE_FOR_CLIENT("reports.page.noticeForClient", "Header and footer",
            "Confidential. Prepared for {clientName} for the {positionTitle} appointment only. It holds personal "
                + "data: do not forward or copy it, or keep it once the appointment is made.", false,
            MaxLength.SENTENCE),
    NOTICE("reports.page.notice", "Header and footer",
            "Confidential. Prepared for the {positionTitle} appointment only. It holds personal data: do not "
                + "forward or copy it, or keep it once the appointment is made.", false, MaxLength.SENTENCE);

    public static final String PAGE = "Confidential reports";

    private final String key;
    private final String area;
    private final String shippedText;
    private final boolean inStandardTemplate;
    private final int maxLength;

    ReportLabel(String key, String area, String shippedText, boolean inStandardTemplate, int maxLength) {
        this.key = key;
        this.area = area;
        this.shippedText = shippedText;
        this.inStandardTemplate = inStandardTemplate;
        this.maxLength = maxLength;
    }

    public String key() {
        return key;
    }

    public String area() {
        return area;
    }

    public String shippedText() {
        return shippedText;
    }

    public boolean inStandardTemplate() {
        return inStandardTemplate;
    }

    public int maxLength() {
        return maxLength;
    }

    /** A candidate's detail rows, in the order a report lists them, each with its label. */
    public static final SequencedMap<DraftFieldKey, ReportLabel> DETAIL_ROWS = detailRows();

    public static ReportLabel detailOf(DraftFieldKey field) {
        ReportLabel label = DETAIL_ROWS.get(field);
        if (label == null) {
            throw new IllegalArgumentException(field + " is not a candidate's detail row");
        }
        return label;
    }

    private static SequencedMap<DraftFieldKey, ReportLabel> detailRows() {
        SequencedMap<DraftFieldKey, ReportLabel> rows = new LinkedHashMap<>();
        rows.put(DraftFieldKey.CURRENT_ROLE, DETAIL_CURRENT_ROLE);
        rows.put(DraftFieldKey.LOCATION, DETAIL_LOCATION);
        rows.put(DraftFieldKey.NATIONALITY, DETAIL_NATIONALITY);
        rows.put(DraftFieldKey.LANGUAGES, DETAIL_LANGUAGES);
        rows.put(DraftFieldKey.CONTACT, DETAIL_CONTACT);
        rows.put(DraftFieldKey.NOTICE_PERIOD, DETAIL_NOTICE_PERIOD);
        rows.put(DraftFieldKey.AVAILABLE_FROM, DETAIL_AVAILABLE_FROM);
        rows.put(DraftFieldKey.MOBILITY, DETAIL_MOBILITY);
        return Collections.unmodifiableSequencedMap(rows);
    }

    /** A label drawn in a table cell or a heading is kept short: a long one would break every report's layout. */
    private static final class MaxLength {

        private static final int LABEL = 40;
        private static final int HEADING = 80;
        private static final int SENTENCE = 300;
    }
}
