package app.lightmove.api.confidentialreport.dto;

/** How much of a draft the review panel may send back, and so how much a drafted entry may hold. */
public final class ReportDraftLimits {

    public static final int LONGEST_VALUE = 4_000;
    public static final int LONGEST_TITLE = 200;
    public static final int MOST_ENTRIES = 30;
    public static final int MOST_FIELDS = 40;
    public static final int MOST_ATTACHMENTS = 10;
    public static final int MOST_WRITTEN_PARTS = 60;

    private ReportDraftLimits() {
    }
}
