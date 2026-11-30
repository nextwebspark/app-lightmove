package app.lightmove.api.confidentialreport.model;

import java.util.List;
import java.util.Map;

/**
 * One employer of the candidate's career, the years spent there, and the roles held, most recent first; {@code
 * written} is what a firm's own template writes for it, by tag.
 */
public record ReportEmployer(String name, String span, List<ReportRole> roles, Map<String, String> written) {

    public ReportEmployer {
        roles = List.copyOf(roles);
        written = written == null ? Map.of() : Map.copyOf(written);
    }

    public ReportEmployer(String name, String span, List<ReportRole> roles) {
        this(name, span, roles, Map.of());
    }
}
