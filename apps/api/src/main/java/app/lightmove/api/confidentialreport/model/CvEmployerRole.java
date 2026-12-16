package app.lightmove.api.confidentialreport.model;

import java.util.List;

/** One role at an employer as the CV words it: title, dates, a line of remit and achievements, each copied. */
public record CvEmployerRole(String title, String dates, String remit, List<String> achievements, String snippet) {

    public CvEmployerRole {
        achievements = achievements == null ? List.of() : List.copyOf(achievements);
    }
}
