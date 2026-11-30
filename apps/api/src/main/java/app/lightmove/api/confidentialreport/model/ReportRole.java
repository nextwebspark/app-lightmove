package app.lightmove.api.confidentialreport.model;

import java.util.List;
import java.util.Map;

/**
 * One role at an employer: its dates as the CV gives them, its title, its remit, what was achieved in it, and what a
 * firm's own template writes for it, by tag.
 */
public record ReportRole(String dates, String title, String remit, List<String> achievements,
                         Map<String, String> written) {

    public ReportRole {
        achievements = List.copyOf(achievements);
        written = written == null ? Map.of() : Map.copyOf(written);
    }

    public ReportRole(String dates, String title, String remit, List<String> achievements) {
        this(dates, title, remit, achievements, Map.of());
    }

    public ReportRole withWritten(Map<String, String> parts) {
        return new ReportRole(dates, title, remit, achievements, parts);
    }
}
