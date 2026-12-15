package app.lightmove.api.universe.service;

import app.lightmove.api.core.config.AssistantSettings;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.strategy.model.CompanyRow;
import app.lightmove.api.strategy.service.StrategyService;
import app.lightmove.api.triagecompany.model.CapturedCompanyDetails;
import app.lightmove.api.triagecompany.model.MandateStages;
import app.lightmove.api.triagecompany.service.TriageCompanyReadService;
import app.lightmove.api.universe.model.CompaniesByActivity;
import app.lightmove.api.universe.model.CompanyCandidates;
import app.lightmove.api.universe.model.CompanyProfile;
import app.lightmove.api.universe.model.DiscoveredCompany;
import app.lightmove.api.universe.model.SimilarCompanies;
import app.lightmove.api.universe.model.UniverseToolContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * The model's side of finding companies by who they are like or what they do — {@link CompanyDiscovery}
 * does the finding; this records each step and keeps what was found for the suggested companies.
 */
@Service
public class CompanyDiscoveryToolkit {

    private static final int DEFAULT_COUNT = 10;
    private static final int MAX_ABOUT = 200;

    private final CompanyDiscovery discovery;
    private final StrategyService strategies;
    private final TriageCompanyReadService triaged;
    private final AssistantSettings settings;

    public CompanyDiscoveryToolkit(CompanyDiscovery discovery, StrategyService strategies,
                                   TriageCompanyReadService triaged, LightMoveProperties properties) {
        this.discovery = discovery;
        this.strategies = strategies;
        this.triaged = triaged;
        this.settings = properties.assistant();
    }

    public CompanyCandidates identifyCompany(UniverseToolContext context, String name, String country,
                                             UniverseToolListener listener) {
        String asked = name == null ? "" : name.strip();
        int step = listener.startStep("Identifying " + (asked.isEmpty() ? "the company" : asked));
        if (asked.isEmpty()) {
            listener.finishStep(step, "No name given");
            return CompanyCandidates.of(List.of());
        }
        CompanyDiscovery.Identified identified = discovery.identify(asked, country, settings.maxVendorSearchesPerAsk());
        listener.countVendorSearches(identified.vendorSearches());
        List<CompanyProfile> profiles = identified.candidates().stream().map(this::profileOf).toList();
        CompanyCandidates candidates = CompanyCandidates.of(withStages(context, profiles));
        listener.finishStep(step, switch (candidates.matches()) {
            case NONE -> "Not found";
            case ONE -> profiles.getFirst().companyName();
            case SEVERAL -> profiles.size() + " companies go by that name";
        });
        return candidates;
    }

    public Optional<SimilarCompanies> findSimilarCompanies(UniverseToolContext context, String companyId,
                                                           List<String> countries, Integer count,
                                                           UniverseToolListener listener) {
        CompanyDiscovery.Found anchor = discovery.anchorOf(companyId).orElse(null);
        if (anchor == null) {
            return Optional.empty();
        }
        List<String> asked = MarketQuery.countriesOf(countries);
        List<String> searched = asked.isEmpty() && anchor.country() != null ? List.of(anchor.country()) : asked;
        int target = targetOf(count);
        int step = listener.startStep("Finding companies like " + anchor.name()
                + (searched.isEmpty() ? "" : " in " + String.join(" or ", searched)));

        CompanyDiscovery.Discovered discovered = discovery.similarTo(anchor, searched, target, offLimits(context),
                settings.maxVendorSearchesPerAsk());
        List<DiscoveredCompany> companies = keep(context, discovered, listener);
        listener.countVendorSearches(discovered.vendorSearches());
        int shortOf = Math.max(0, target - companies.size());
        listener.finishStep(step, describe(companies, discovered.loosened(), shortOf));
        CompanyProfile profile = withStages(context, List.of(profileOf(anchor))).getFirst();
        return Optional.of(new SimilarCompanies(profile, companies, discovered.loosened(),
                discovered.searchedLinkedIn(), shortOf, null));
    }

    public CompaniesByActivity searchCompaniesByActivity(UniverseToolContext context, List<String> words,
                                                         List<String> countries, List<String> industries,
                                                         Long minEmployees, Long maxEmployees, Integer count,
                                                         UniverseToolListener listener) {
        List<String> asked = MarketQuery.cleaned(words);
        List<String> searched = MarketQuery.countriesOf(countries);
        List<String> sectors = MarketQuery.industriesOf(industries);
        int target = targetOf(count);
        int step = listener.startStep("Searching for " + String.join(" ", asked) + " companies"
                + (searched.isEmpty() ? "" : " in " + String.join(" or ", searched)));

        CompanyDiscovery.Discovered discovered = discovery.byActivity(asked, searched, sectors, minEmployees,
                maxEmployees, target, offLimits(context), settings.maxVendorSearchesPerAsk());
        List<DiscoveredCompany> companies = keep(context, discovered, listener);
        listener.countVendorSearches(discovered.vendorSearches());
        int shortOf = Math.max(0, target - companies.size());
        listener.finishStep(step, describe(companies, List.of(), shortOf));
        return new CompaniesByActivity(asked, companies, discovered.searchedLinkedIn(), shortOf);
    }

    /** Recorded so {@code proposeCompanies} accepts them: a database row by its account id, a LinkedIn page by its slug. */
    private List<DiscoveredCompany> keep(UniverseToolContext context, CompanyDiscovery.Discovered discovered,
                                         UniverseToolListener listener) {
        List<DiscoveredCompany> companies = new ArrayList<>();
        for (CompanyDiscovery.Found one : discovered.companies()) {
            if (one.row() != null) {
                listener.found(List.of(one.row().apolloAccountId()));
                companies.add(fromRow(one.row(), one.sharedNiche()));
                continue;
            }
            CapturedCompanyDetails details = one.details();
            if (details == null) {
                continue;
            }
            listener.researched(one.page().linkedinSlug(), details);
            companies.add(new DiscoveredCompany(null, one.page().linkedinSlug(), details.companyName(),
                    details.industry(), details.companyCountry(), details.companyCity(), details.numEmployees(),
                    one.sharedNiche(), null));
        }
        MandateStages stages = triaged.stagesOf(context.workspaceId(), context.projectId(),
                companies.stream().map(DiscoveredCompany::apolloAccountId).filter(Objects::nonNull).toList(),
                companies.stream().map(DiscoveredCompany::companyName).toList());
        return companies.stream()
                .map(company -> company.inMandateAs(
                        stages.stageTokenOf(company.apolloAccountId(), company.companyName())))
                .toList();
    }

    private List<CompanyProfile> withStages(UniverseToolContext context, List<CompanyProfile> profiles) {
        MandateStages stages = triaged.stagesOf(context.workspaceId(), context.projectId(),
                profiles.stream().map(CompanyProfile::apolloAccountId).filter(Objects::nonNull).toList(),
                profiles.stream().map(CompanyProfile::companyName).toList());
        return profiles.stream()
                .map(profile -> profile.inMandateAs(stages.stageTokenOf(profile.apolloAccountId(), profile.companyName())))
                .toList();
    }

    private CompanyProfile profileOf(CompanyDiscovery.Found company) {
        List<String> niche = discovery.nicheOf(company);
        if (company.row() != null) {
            CompanyRow row = company.row();
            return new CompanyProfile(row.apolloAccountId(), company.slug(), row.companyName(), row.industry(),
                    row.companyCountry(), row.companyCity(), row.numEmployees(), shortened(row.shortDescription()),
                    niche, null);
        }
        CapturedCompanyDetails details = company.details();
        return new CompanyProfile(null, company.page().linkedinSlug(), company.name(),
                details == null ? null : details.industry(), company.country(),
                details == null ? null : details.companyCity(), company.employees(),
                shortened(company.page().about()), niche, null);
    }

    private Set<String> offLimits(UniverseToolContext context) {
        return Set.copyOf(strategies.scopeOf(context.workspaceId(), context.projectId()).offLimitsAccountIds());
    }

    private int targetOf(Integer count) {
        int asked = count == null || count < 1 ? DEFAULT_COUNT : count;
        return Math.min(asked, settings.toolRowLimit());
    }

    private static DiscoveredCompany fromRow(CompanyRow row, List<String> sharedNiche) {
        return new DiscoveredCompany(row.apolloAccountId(), null, row.companyName(), row.industry(),
                row.companyCountry(), row.companyCity(), row.numEmployees(),
                sharedNiche.stream().limit(5).toList(), null);
    }

    /** "8 found · 2 from LinkedIn · widened the size … · 2 short". */
    static String describe(List<DiscoveredCompany> companies, List<String> loosened, int shortOf) {
        if (companies.isEmpty()) {
            return "None found";
        }
        List<String> parts = new ArrayList<>();
        parts.add(companies.size() + " found");
        long fromLinkedIn = companies.stream().filter(company -> company.apolloAccountId() == null).count();
        if (fromLinkedIn > 0) {
            parts.add(fromLinkedIn + " from LinkedIn");
        }
        loosened.forEach(parts::add);
        long held = companies.stream().filter(company -> company.mandateStage() != null).count();
        if (held > 0) {
            parts.add(held + " already in the mandate");
        }
        if (shortOf > 0) {
            parts.add(shortOf + " short");
        }
        return String.join(" · ", parts);
    }

    private static String shortened(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String flattened = text.replaceAll("\\s+", " ").strip();
        return flattened.length() <= MAX_ABOUT ? flattened : flattened.substring(0, MAX_ABOUT) + "…";
    }
}
