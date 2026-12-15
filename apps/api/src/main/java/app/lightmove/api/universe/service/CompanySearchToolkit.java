package app.lightmove.api.universe.service;

import app.lightmove.api.strategy.service.IndustryAdjacency;
import app.lightmove.api.triagecompany.service.TriageCompanyReadService;
import app.lightmove.api.universe.model.CompanyMatches;
import app.lightmove.api.universe.model.MarketCompanySummary;
import app.lightmove.api.universe.model.MarketShape;
import app.lightmove.api.universe.model.UniverseToolContext;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** The two tools that read the company universe. */
@Service
@RequiredArgsConstructor
public class CompanySearchToolkit {

    private final MarketSearch market;
    private final IndustryAdjacency adjacency;
    private final TriageCompanyReadService triaged;

    public CompanyMatches searchCompanyUniverse(UniverseToolContext context, List<String> countries,
                                                List<String> industries, String keyword, String companyName,
                                                Long minEmployees, Long maxEmployees, UniverseToolListener listener) {
        List<String> askedCountries = MarketQuery.countriesOf(countries);
        List<String> askedIndustries = MarketQuery.industriesOf(industries);
        int step = listener.startStep(describeSearch(askedCountries, askedIndustries, keyword, companyName,
                minEmployees, maxEmployees));
        CompanyMatches found = market.matching(MarketQuery.scopeOf(askedCountries, askedIndustries, keyword,
                companyName, minEmployees, maxEmployees));
        CompanyMatches matches = found
                .withMandateStages(triaged.stagesOf(context.workspaceId(), context.projectId(),
                        found.companies().stream().map(MarketCompanySummary::apolloAccountId).toList(),
                        found.companies().stream().map(MarketCompanySummary::companyName).toList()))
                .withAdjacentIndustries(adjacentTo(askedIndustries))
                .withUnrecognisedSpellings(MarketQuery.unrecognised(askedCountries, askedIndustries));
        listener.found(matches.companies().stream().map(MarketCompanySummary::apolloAccountId).toList());
        listener.finishStep(step, describeMatches(matches));
        return matches;
    }

    public MarketShape describeMarket(UniverseToolContext context, UniverseToolListener listener) {
        int step = listener.startStep("Checking how countries and industries are spelled");
        MarketShape shape = market.shape();
        listener.finishStep(step, null);
        return shape;
    }

    /** Each industry's neighbours, once, leaving out the industries the search already covers. */
    private List<String> adjacentTo(List<String> industries) {
        Set<String> asked = industries.stream()
                .map(industry -> industry.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        return industries.stream()
                .flatMap(industry -> adjacency.neighboursOf(industry).stream())
                .filter(neighbour -> !asked.contains(neighbour.toLowerCase(Locale.ROOT)))
                .distinct()
                .toList();
    }

    /** "Searching retail or hospitality companies named Lulu in United Arab Emirates with 500–5,000 staff". */
    static String describeSearch(List<String> countries, List<String> industries, String keyword,
                                 String companyName, Long minEmployees, Long maxEmployees) {
        StringBuilder label = new StringBuilder("Searching ");
        if (!industries.isEmpty()) {
            label.append(String.join(" or ", industries)).append(' ');
        }
        if (hasText(keyword)) {
            label.append('"').append(keyword.strip()).append("\" ");
        }
        label.append("companies");
        if (hasText(companyName)) {
            label.append(" named ").append(companyName.strip());
        }
        if (!countries.isEmpty()) {
            label.append(" in ").append(String.join(" or ", countries));
        }
        String staff = describeStaff(minEmployees, maxEmployees);
        if (staff != null) {
            label.append(" with ").append(staff);
        }
        return label.toString();
    }

    static String describeMatches(CompanyMatches matches) {
        if (matches.matched() == 0) {
            return "No companies matched";
        }
        String matched = String.format(Locale.ROOT, "%,d matched", matches.matched());
        String described = matches.showing() < matches.matched()
                ? matched + ", showing the top " + matches.showing()
                : matched;
        long held = matches.alreadyInMandate();
        return held == 0 ? described : described + " · " + held + " already in the mandate";
    }

    private static String describeStaff(Long min, Long max) {
        if (min != null && max != null) {
            return String.format(Locale.ROOT, "%,d–%,d staff", min, max);
        }
        if (min != null) {
            return String.format(Locale.ROOT, "at least %,d staff", min);
        }
        return max == null ? null : String.format(Locale.ROOT, "up to %,d staff", max);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
