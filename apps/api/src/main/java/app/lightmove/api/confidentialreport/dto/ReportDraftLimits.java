package app.lightmove.api.confidentialreport.dto;

/** How much of a draft the review panel may send back. */
final class ReportDraftLimits {

    static final int LONGEST_VALUE = 4_000;
    static final int LONGEST_TITLE = 200;
    static final int MOST_ENTRIES = 30;
    static final int MOST_FIELDS = 40;

    private ReportDraftLimits() {
    }
}
