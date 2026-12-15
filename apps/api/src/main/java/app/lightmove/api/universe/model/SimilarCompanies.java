package app.lightmove.api.universe.model;

import java.util.List;

/** Companies like {@code anchor}, closest first, and each criterion given up to reach the number asked for. */
public record SimilarCompanies(CompanyProfile anchor, List<DiscoveredCompany> companies, List<String> loosened,
                               boolean searchedLinkedIn, int shortOf, String note) {

    public static SimilarCompanies refused(String note) {
        return new SimilarCompanies(null, List.of(), List.of(), false, 0, note);
    }
}
