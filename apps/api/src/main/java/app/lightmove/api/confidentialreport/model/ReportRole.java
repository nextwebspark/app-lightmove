package app.lightmove.api.confidentialreport.model;

import java.util.List;

/** One role at an employer: its dates as the CV gives them, its title, its remit, and what was achieved in it. */
public record ReportRole(String dates, String title, String remit, List<String> achievements) {

    public ReportRole {
        achievements = List.copyOf(achievements);
    }
}
