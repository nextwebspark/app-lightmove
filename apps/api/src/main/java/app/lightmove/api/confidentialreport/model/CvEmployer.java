package app.lightmove.api.confidentialreport.model;

import java.util.List;

/** An employer of a CV's career and the roles held there, most recent first. */
public record CvEmployer(String name, List<CvEmployerRole> roles) {

    public CvEmployer {
        roles = List.copyOf(roles);
    }
}
