package app.lightmove.api.confidentialreport.constant;

/**
 * Every label and line of a confidential report a super admin may reword in Platform → Wording, with the text this
 * release ships; {@code wording/report.catalogue.json} is written from it. A label {@code inStandardTemplate} is a
 * whole run of the Standard template, reworded where the template is drawn; the rest are filled in by code, and a
 * candidate's detail rows reach an uploaded template too.
 */
public enum ReportLabel {

    COVER_TITLE("reports.cover.title", "Cover", "Confidential report", true),
    COVER_CANDIDATE_FOR("reports.cover.candidateFor", "Cover", "Candidate for {positionTitle}", true),
    DETAILS_HEADING("reports.details.heading", "Candidate details", "Candidate details", true),
    DETAIL_CURRENT_ROLE("reports.details.currentRole", "Candidate details", "Current role", false),
    DETAIL_LOCATION("reports.details.location", "Candidate details", "Location", false),
    DETAIL_NATIONALITY("reports.details.nationality", "Candidate details", "Nationality", false),
    DETAIL_LANGUAGES("reports.details.languages", "Candidate details", "Languages", false),
    DETAIL_CONTACT("reports.details.contact", "Candidate details", "Contact", false),
    DETAIL_NOTICE_PERIOD("reports.details.noticePeriod", "Candidate details", "Notice period", false),
    DETAIL_AVAILABLE_FROM("reports.details.availableFrom", "Candidate details", "Available from", false),
    DETAIL_MOBILITY("reports.details.mobility", "Candidate details", "Mobility", false),
    NOT_DISCLOSED("reports.details.notDisclosed", "Candidate details", "Not disclosed", false),
    PACKAGE_HEADING("reports.package.heading", "Package", "Package", true),
    PACKAGE_CURRENT("reports.package.current", "Package", "Current", true),
    PACKAGE_EXPECTED("reports.package.expected", "Package", "Expected", true),
    PACKAGE_TOTAL("reports.package.total", "Package", "Total", true),
    PACKAGE_ANNUAL_IN_CURRENCY("reports.package.annualInCurrency", "Package", "{currency}, annual", false),
    PACKAGE_ANNUAL("reports.package.annual", "Package", "annual", false),
    PACKAGE_BASE("reports.package.base", "Package", "Base", false),
    PACKAGE_BONUS("reports.package.bonus", "Package", "Bonus", false),
    PACKAGE_ALLOWANCES("reports.package.allowances", "Package", "Allowances", false),
    PACKAGE_LONG_TERM_INCENTIVE("reports.package.longTermIncentive", "Package", "LTIP", false),
    CAREER_HEADING("reports.career.heading", "Career", "Career summary", true),
    EDUCATION_HEADING("reports.education.heading", "Education", "Education and training", true),
    TRAINING_HEADING("reports.education.trainingHeading", "Education", "Training and certificates", true),
    EVALUATION_HEADING("reports.evaluation.heading", "Evaluation", "Evaluation", true),
    EVALUATION_SUMMARY("reports.evaluation.summary", "Evaluation", "Summary", true),
    EVALUATION_BRINGS("reports.evaluation.brings", "Evaluation", "What the candidate brings", true),
    EVALUATION_WORKING_STYLE("reports.evaluation.workingStyle", "Evaluation", "Personality and working style", true),
    EVALUATION_MOTIVATION("reports.evaluation.motivation", "Evaluation", "Motivation", true),
    COMPETENCIES_HEADING("reports.competencies.heading", "Competencies", "Competency assessment", true),
    COMPETENCIES_INTRO("reports.competencies.intro", "Competencies",
            "Scored out of 10 against the competencies in the position's brief, weighted as agreed for this "
                + "appointment.", false),
    COMPETENCIES_OVERALL("reports.competencies.overallScore", "Competencies", "Overall score", true),
    COMPETENCIES_GROUP_SHARE("reports.competencies.groupShare", "Competencies", "{share}% of the overall score",
            false),
    CONSULTANT_HEADING("reports.consultant.heading", "Consultant", "Consultant contact", true),
    PAGE_CONFIDENTIAL("reports.page.confidential", "Header and footer", "Confidential", true),
    PAGE_RUNNING_FOOTER("reports.page.runningFooter", "Header and footer",
            "{candidateName} · {positionTitle} · Confidential", true),
    PAGE_DATE("reports.page.date", "Header and footer", "Date", true),
    PAGE_PREPARED_BY("reports.page.preparedBy", "Header and footer", "Prepared by", true),
    NOTICE_FOR_CLIENT("reports.page.noticeForClient", "Header and footer",
            "Confidential. Prepared for {clientName} for the {positionTitle} appointment only. It holds personal "
                + "data: do not forward or copy it, or keep it once the appointment is made.", false),
    NOTICE("reports.page.notice", "Header and footer",
            "Confidential. Prepared for the {positionTitle} appointment only. It holds personal data: do not "
                + "forward or copy it, or keep it once the appointment is made.", false);

    public static final String PAGE = "Confidential reports";

    private final String key;
    private final String area;
    private final String shippedText;
    private final boolean inStandardTemplate;

    ReportLabel(String key, String area, String shippedText, boolean inStandardTemplate) {
        this.key = key;
        this.area = area;
        this.shippedText = shippedText;
        this.inStandardTemplate = inStandardTemplate;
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

    /** The label of a candidate's detail row. */
    public static ReportLabel detailOf(DraftFieldKey field) {
        return switch (field) {
            case CURRENT_ROLE -> DETAIL_CURRENT_ROLE;
            case LOCATION -> DETAIL_LOCATION;
            case NATIONALITY -> DETAIL_NATIONALITY;
            case LANGUAGES -> DETAIL_LANGUAGES;
            case CONTACT -> DETAIL_CONTACT;
            case NOTICE_PERIOD -> DETAIL_NOTICE_PERIOD;
            case AVAILABLE_FROM -> DETAIL_AVAILABLE_FROM;
            case MOBILITY -> DETAIL_MOBILITY;
            default -> throw new IllegalArgumentException(field + " is not a candidate's detail row");
        };
    }
}
