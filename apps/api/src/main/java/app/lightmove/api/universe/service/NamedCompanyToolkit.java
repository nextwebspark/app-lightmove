package app.lightmove.api.universe.service;

import static app.lightmove.api.universe.model.NamedCompanyFinding.Status.NOT_CHECKED;
import static app.lightmove.api.universe.model.NamedCompanyFinding.Status.OFF_LIMITS;
import static app.lightmove.api.universe.model.NamedCompanyFinding.Status.RESEARCHED;
import static app.lightmove.api.universe.model.NamedCompanyFinding.Status.UNIVERSE;
import static app.lightmove.api.universe.model.NamedCompanyFinding.Status.UNVERIFIED;

import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.strategy.service.StrategyService;
import app.lightmove.api.triagecompany.model.CapturedCompanyDetails;
import app.lightmove.api.triagecompany.model.MandateStages;
import app.lightmove.api.triagecompany.service.TriageCompanyReadService;
import app.lightmove.api.universe.model.NamedCompanies;
import app.lightmove.api.universe.model.NamedCompanyFinding;
import app.lightmove.api.universe.model.NamedCompanyRequest;
import app.lightmove.api.universe.model.UniverseToolContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * The model's side of checking companies it knows of by name — local ones and the global companies
 * operating in the country. {@link NamedCompanyResolver} does the checking; this records it as a step
 * and keeps what was found for the card.
 */
@Service
public class NamedCompanyToolkit {

    private final NamedCompanyResolver resolver;
    private final StrategyService strategies;
    private final TriageCompanyReadService triaged;
    private final int maxNames;

    public NamedCompanyToolkit(NamedCompanyResolver resolver, StrategyService strategies,
                               TriageCompanyReadService triaged, LightMoveProperties properties) {
        this.resolver = resolver;
        this.strategies = strategies;
        this.triaged = triaged;
        this.maxNames = properties.assistant().maxNamesPerLookup();
    }

    public NamedCompanies lookUpCompaniesByName(UniverseToolContext context, List<NamedCompanyRequest> companies,
                                                String country, UniverseToolListener listener) {
        List<NamedCompanyRequest> asked = requested(companies);
        int step = listener.startStep("Checking " + asked.size() + " "
                + (asked.size() == 1 ? "company" : "companies") + " from knowledge");

        Set<String> offLimits = Set.copyOf(
                strategies.scopeOf(context.workspaceId(), context.projectId()).offLimitsAccountIds());
        NamedCompanyResolver.Resolution resolution = resolver.resolve(asked, country, offLimits);
        MandateStages stages = triaged.stagesOf(context.workspaceId(), context.projectId(),
                resolution.names().stream().map(one -> one.finding().apolloAccountId()).toList(),
                resolution.names().stream().map(one -> one.finding().companyName()).toList());
        List<NamedCompanyFinding> findings = new ArrayList<>();
        for (NamedCompanyResolver.ResolvedName one : resolution.names()) {
            NamedCompanyFinding finding = one.finding().status() == UNIVERSE || one.finding().status() == RESEARCHED
                    ? one.finding().inMandateAs(
                            stages.stageTokenOf(one.finding().apolloAccountId(), one.finding().companyName()))
                    : one.finding();
            findings.add(finding);
            record(listener, finding, one.details());
        }
        listener.countVendorSearches(resolution.vendorSearches());

        listener.finishStep(step, describe(findings));
        return new NamedCompanies(findings, null);
    }

    private static void record(UniverseToolListener listener, NamedCompanyFinding finding,
                               CapturedCompanyDetails details) {
        String key = switch (finding.status()) {
            case UNIVERSE -> {
                listener.found(List.of(finding.apolloAccountId()));
                yield finding.apolloAccountId();
            }
            case RESEARCHED -> {
                listener.researched(finding.linkedinSlug(), details);
                yield finding.linkedinSlug();
            }
            default -> null;
        };
        if (key != null && finding.operates() != null) {
            listener.operates(key, finding.operates());
        }
    }

    private List<NamedCompanyRequest> requested(List<NamedCompanyRequest> companies) {
        if (companies == null) {
            return List.of();
        }
        Set<String> seen = new HashSet<>();
        return companies.stream()
                .filter(company -> company != null && company.name() != null && !company.name().isBlank())
                .map(company -> new NamedCompanyRequest(company.name().strip(),
                        company.localOperator() == null || company.localOperator().isBlank()
                                ? null : company.localOperator().strip()))
                .filter(company -> seen.add(company.name().toLowerCase(Locale.ROOT)))
                .limit(maxNames)
                .toList();
    }

    /** "3 in the universe · 2 researched · 2 global · 1 couldn't be verified". */
    static String describe(List<NamedCompanyFinding> findings) {
        Map<NamedCompanyFinding.Status, Long> counts = findings.stream()
                .collect(Collectors.groupingBy(NamedCompanyFinding::status, Collectors.counting()));
        Map<NamedCompanyFinding.Status, Function<Long, String>> phrases = new LinkedHashMap<>();
        phrases.put(UNIVERSE, count -> count + " in the universe");
        phrases.put(RESEARCHED, count -> count + " researched");
        phrases.put(OFF_LIMITS, count -> count + " off limits");
        phrases.put(UNVERIFIED, count -> count + " couldn't be verified");
        phrases.put(NOT_CHECKED, count -> count + " not checked in time");
        List<String> parts = new ArrayList<>(phrases.entrySet().stream()
                .filter(phrase -> counts.containsKey(phrase.getKey()))
                .map(phrase -> phrase.getValue().apply(counts.get(phrase.getKey())))
                .toList());
        long global = findings.stream().filter(NamedCompanyFinding::global).count();
        if (global > 0) {
            parts.add(Math.min(parts.size(), 2), global + " global");
        }
        long held = findings.stream().filter(finding -> finding.mandateStage() != null).count();
        if (held > 0) {
            parts.add(held + " already in the mandate");
        }
        return parts.isEmpty() ? "Nothing to check" : String.join(" · ", parts);
    }
}
