package app.lightmove.api.confidentialreport.model;

import java.util.List;

/** One employer of the candidate's career, the years spent there, and the roles held, most recent first. */
public record ReportEmployer(String name, String span, List<ReportRole> roles) {

    public ReportEmployer {
        roles = List.copyOf(roles);
    }
}
