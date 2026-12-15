package app.lightmove.api.assistant.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.lightmove.api.assistant.model.AssistantStep;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.enrichment.company.model.VendorCompanyRecord;
import app.lightmove.api.strategy.model.CompanyExclusion;
import app.lightmove.api.strategy.model.CompanyRow;
import app.lightmove.api.strategy.model.CompanyScope;
import app.lightmove.api.strategy.service.StrategyService;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import app.lightmove.api.triagecompany.model.MandateStages;
import app.lightmove.api.triagecompany.service.TriageCompanyReadService;
import app.lightmove.api.universe.model.CompaniesByActivity;
import app.lightmove.api.universe.model.CompanyCandidates;
import app.lightmove.api.universe.model.CompanyProfile;
import app.lightmove.api.universe.model.DiscoveredCompany;
import app.lightmove.api.universe.model.SimilarCompanies;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

/** What finding a company, its peers and companies by activity tells the person waiting, and keeps for the card. */
class CompanyDiscoveryToolsTest {

    private static final String UAE = "United Arab Emirates";

    private final CompanyDiscovery discovery = mock(CompanyDiscovery.class);
    private final StrategyService strategies = mock(StrategyService.class);
    private final TriageCompanyReadService triaged = mock(TriageCompanyReadService.class);
    private final TurnRecorder recorder = new TurnRecorder(step -> { });

    @BeforeEach
    void unfiltered() {
        when(strategies.scopeOf(any(), any())).thenReturn(CompanyScope.unfiltered());
        when(triaged.stagesOf(any(), any(), any(), any())).thenReturn(MandateStages.NONE);
        when(discovery.nicheOf(any())).thenReturn(List.of("luxury watches"));
    }

    @Test
    @DisplayName("a blank name is answered with nobody, and nothing is searched")
    void identifiesNobodyFromABlankName() {
        CompanyCandidates candidates = tools().identifyCompany("  ", UAE, context());

        assertThat(candidates.matches()).isEqualTo(CompanyCandidates.Match.NONE);
        assertThat(recorder.steps()).singleElement().satisfies(step -> {
            assertThat(step.label()).isEqualTo("Identifying the company");
            assertThat(step.detail()).isEqualTo("No name given");
        });
        verifyNoInteractions(discovery);
    }

    @Test
    @DisplayName("namesakes are all offered, each with the stage the mandate holds it at, and the searches are counted")
    void offersEveryNamesake() {
        when(discovery.identify("Seddiqi", UAE, 15)).thenReturn(new CompanyDiscovery.Identified(List.of(
                CompanyDiscovery.Found.of(row("seddiqi", "Ahmed Seddiqi & Sons", 950)),
                CompanyDiscovery.Found.of(page("seddiqi-holding", "Seddiqi Holding", 120))), 2));
        when(triaged.stagesOf(any(), any(), any(), any())).thenReturn(new MandateStages(
                Map.of("seddiqi", TriageCompanyStatus.SHORTLISTED), Map.of()));

        CompanyCandidates candidates = tools().identifyCompany(" Seddiqi ", UAE, context());

        assertThat(candidates.matches()).isEqualTo(CompanyCandidates.Match.SEVERAL);
        assertThat(candidates.candidates()).extracting(CompanyProfile::mandateStage)
                .containsExactly("shortlisted", null);
        assertThat(recorder.vendorSearches()).isEqualTo(2);
        assertThat(recorder.steps()).singleElement().satisfies(step -> {
            assertThat(step.label()).isEqualTo("Identifying Seddiqi");
            assertThat(step.detail()).isEqualTo("2 companies go by that name");
        });
    }

    @Test
    @DisplayName("one match is named in the step, and none says it was not found")
    void namesTheOneMatch() {
        when(discovery.identify(eq("Seddiqi"), any(), anyInt())).thenReturn(new CompanyDiscovery.Identified(
                List.of(CompanyDiscovery.Found.of(row("seddiqi", "Ahmed Seddiqi & Sons", 950))), 0));
        when(discovery.identify(eq("Nobody"), any(), anyInt()))
                .thenReturn(new CompanyDiscovery.Identified(List.of(), 1));

        tools().identifyCompany("Seddiqi", null, context());
        tools().identifyCompany("Nobody", null, context());

        assertThat(recorder.steps()).extracting(AssistantStep::detail)
                .containsExactly("Ahmed Seddiqi & Sons", "Not found");
    }

    @Test
    @DisplayName("an id nobody has is refused with what to do instead, and no step is shown")
    void refusesAnUnknownAnchor() {
        when(discovery.anchorOf("nobody")).thenReturn(Optional.empty());

        SimilarCompanies similar = tools().findSimilarCompanies("nobody", null, null, context());

        assertThat(similar.note()).isEqualTo("No company has that id. Call identifyCompany and pass the "
                + "apolloAccountId or linkedinSlug it returns.");
        assertThat(recorder.steps()).isEmpty();
    }

    @Test
    @DisplayName("peers are looked for in the company's own country, kept for the card, and the step says what was given up")
    void findsPeersInTheAnchorsCountry() {
        CompanyDiscovery.Found anchor = CompanyDiscovery.Found.of(row("seddiqi", "Ahmed Seddiqi & Sons", 950));
        when(discovery.anchorOf("seddiqi")).thenReturn(Optional.of(anchor));
        when(strategies.scopeOf(any(), any())).thenReturn(new CompanyScope(List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), null, null, List.of("barred"), CompanyExclusion.NONE, null));
        when(discovery.similarTo(eq(anchor), eq(List.of(UAE)), eq(10), eq(Set.of("barred")), eq(15)))
                .thenReturn(new CompanyDiscovery.Discovered(List.of(
                        new CompanyDiscovery.Found(row("rivoli", "Rivoli Group", 1_200), null,
                                List.of("luxury watches", "watch retail")),
                        new CompanyDiscovery.Found(null, page("tanagra", "Tanagra", 300), List.of("watch retail")),
                        new CompanyDiscovery.Found(null, page("unnamed", null, 10), List.of())),
                        List.of("dropped the size limit"), true, 3));

        SimilarCompanies similar = tools().findSimilarCompanies("seddiqi", null, null, context());

        assertThat(similar.companies()).extracting(DiscoveredCompany::companyName)
                .containsExactly("Rivoli Group", "Tanagra");
        assertThat(similar.shortOf()).isEqualTo(8);
        assertThat(recorder.foundAccountIds()).containsExactly("rivoli");
        assertThat(recorder.researched()).containsOnlyKeys("tanagra");
        assertThat(recorder.vendorSearches()).isEqualTo(3);
        assertThat(recorder.steps()).singleElement().satisfies(step -> {
            assertThat(step.label()).isEqualTo("Finding companies like Ahmed Seddiqi & Sons in United Arab Emirates");
            assertThat(step.detail()).isEqualTo("2 found · 1 from LinkedIn · dropped the size limit · 8 short");
        });
    }

    @Test
    @DisplayName("companies by activity are counted against the row limit, and a company the mandate holds is said so")
    void searchesByActivity() {
        when(discovery.byActivity(eq(List.of("watch", "distributor")), eq(List.of("Qatar")), anyList(), any(), any(),
                eq(25), any(), eq(15))).thenReturn(new CompanyDiscovery.Discovered(List.of(
                new CompanyDiscovery.Found(row("ajmal", "Ajmal Watches", 80), null, List.of("watch"))),
                List.of(), false, 0));
        when(triaged.stagesOf(any(), any(), any(), any())).thenReturn(new MandateStages(
                Map.of("ajmal", TriageCompanyStatus.IN_UNIVERSE), Map.of()));

        CompaniesByActivity found = tools().searchCompaniesByActivity(List.of("watch", "distributor"),
                List.of("Qatar"), null, null, null, 40, context());

        assertThat(found.companies()).extracting(DiscoveredCompany::mandateStage).containsExactly("inUniverse");
        assertThat(found.shortOf()).isEqualTo(24);
        verify(discovery).byActivity(any(), any(), any(), any(), any(), eq(25), any(), eq(15));
        assertThat(recorder.steps()).singleElement().satisfies(step -> {
            assertThat(step.label()).isEqualTo("Searching for watch distributor companies in Qatar");
            assertThat(step.detail()).isEqualTo("1 found · 1 already in the mandate · 24 short");
        });
    }

    private CompanyDiscoveryTools tools() {
        LightMoveProperties properties = mock(LightMoveProperties.class, RETURNS_DEEP_STUBS);
        when(properties.assistant().maxVendorSearchesPerAsk()).thenReturn(15);
        when(properties.assistant().toolRowLimit()).thenReturn(25);
        return new CompanyDiscoveryTools(discovery, strategies, triaged, properties);
    }

    private ToolContext context() {
        return new ToolContext(new AssistantToolContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                recorder).asMap());
    }

    private static CompanyRow row(String id, String name, int employees) {
        return CompanyDiscoveryTest.row(id, name, "retail", employees);
    }

    private static VendorCompanyRecord page(String slug, String name, int employees) {
        return new VendorCompanyRecord(slug, name, "Retail", UAE, "Dubai", employees, null,
                "https://www.linkedin.com/company/" + slug, null, null, null, List.of("watches"), "{}");
    }
}
