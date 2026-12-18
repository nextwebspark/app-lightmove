package app.lightmove.api.assistant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.lightmove.api.assistant.model.AssistantProposal;
import app.lightmove.api.assistant.model.AssistantStepEvent;
import app.lightmove.api.assistant.tool.AssistantToolContext;
import app.lightmove.api.assistant.tool.CandidateTools;
import app.lightmove.api.assistant.tool.CompanyDetailTools;
import app.lightmove.api.assistant.tool.CompanyDiscoveryTools;
import app.lightmove.api.assistant.tool.CompanySearchTools;
import app.lightmove.api.assistant.tool.NamedCompanyTools;
import app.lightmove.api.assistant.tool.ProposalTools;
import app.lightmove.api.assistant.tool.SectorTools;
import app.lightmove.api.assistant.tool.TurnRecorder;
import app.lightmove.api.candidate.dto.CandidateListCriteria;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.CandidatesResponse;
import app.lightmove.api.candidate.model.CandidateDossier;
import app.lightmove.api.candidate.model.CandidateStatusDefinition;
import app.lightmove.api.candidate.model.PipelineCatalog;
import app.lightmove.api.candidate.service.CandidatePipelineCatalog;
import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.core.config.AssistantSettings;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.enrichment.company.model.CompanyActivityQuery;
import app.lightmove.api.enrichment.company.model.VendorCompanyRecord;
import app.lightmove.api.enrichment.company.model.VendorSearchAllowance;
import app.lightmove.api.enrichment.company.service.CompanyResearch;
import app.lightmove.api.position.service.PositionService;
import app.lightmove.api.strategy.constant.CompanySortField;
import app.lightmove.api.strategy.constant.SortDirection;
import app.lightmove.api.strategy.dto.FacetCount;
import app.lightmove.api.strategy.dto.SectorGroup;
import app.lightmove.api.strategy.model.CompanyExclusion;
import app.lightmove.api.strategy.model.CompanyRow;
import app.lightmove.api.strategy.model.CompanyScope;
import app.lightmove.api.strategy.model.NumericRange;
import app.lightmove.api.strategy.model.ScopeBreakdown;
import app.lightmove.api.strategy.model.ScoredCompanyRow;
import app.lightmove.api.strategy.model.SimilarityScope;
import app.lightmove.api.strategy.service.ApolloCompanyQueryService;
import app.lightmove.api.strategy.service.IndustryAdjacency;
import app.lightmove.api.strategy.service.SectorTaxonomy;
import app.lightmove.api.strategy.service.StrategyService;
import app.lightmove.api.strategy.service.UniverseFacets;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import app.lightmove.api.triagecompany.dto.TriageCompaniesResponse;
import app.lightmove.api.triagecompany.dto.TriageCompanyResponse;
import app.lightmove.api.triagecompany.model.CapturedCompanyDetails;
import app.lightmove.api.triagecompany.model.MandateStages;
import app.lightmove.api.triagecompany.model.TriageCompanyFilters;
import app.lightmove.api.triagecompany.model.TriageCompanyMatches;
import app.lightmove.api.triagecompany.service.TriageCompanyReadService;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * What every reading tool answers, reports and keeps through Spring AI's own callbacks, held at
 * {@code golden/assistant-tools/behaviour.json}; rerun with {@code -Dgolden.record=true} after a deliberate change.
 */
@SpringJUnitConfig(AssistantToolBehaviourTest.Config.class)
class AssistantToolBehaviourTest {

    /** The source tree, not target/: a recording is written back where it is committed from. */
    private static final Path GOLDEN = moduleRoot().resolve("src/test/resources/golden/assistant-tools/behaviour.json");

    private static final UUID USER = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID WORKSPACE = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID PROJECT = UUID.fromString("00000000-0000-4000-8000-000000000003");
    private static final UUID FATIMA = UUID.fromString("00000000-0000-4000-8000-0000000000f1");
    private static final UUID NAMELESS = UUID.fromString("00000000-0000-4000-8000-0000000000f2");
    private static final UUID RESTRICTED = UUID.fromString("00000000-0000-4000-8000-0000000000f3");

    private static final String UAE = "United Arab Emirates";
    private static final List<String> NICHE = List.of("luxury watches", "watch retail", "jewellery");
    private static final List<String> RETAIL_SECTOR = List.of("retail", "luxury goods & jewelry");

    private static final CompanyRow LULU = row("lulu", "Lulu Group International", "retail", UAE, "Abu Dhabi",
            50_000, null, List.of("hypermarkets"));
    private static final CompanyRow LANDMARK = row("landmark", "Landmark Group", "retail", UAE, "Dubai", 45_000,
            null, List.of("fashion retail"));
    private static final CompanyRow MAF = row("maf", "Majid Al Futtaim", "retail", UAE, "Dubai", 27_600,
            "majid-al-futtaim", List.of("shopping malls"));
    private static final CompanyRow BARRED = row("barred", "Barred Co", "retail", UAE, "Dubai", 500, null, List.of());
    private static final CompanyRow SEDDIQI = row("seddiqi", "Ahmed Seddiqi & Sons", "luxury goods & jewelry", UAE,
            "Dubai", 950, "seddiqi-sons", NICHE);
    private static final CompanyRow RIVOLI = row("rivoli", "Rivoli Group", "retail", UAE, "Dubai", 1_200, null,
            List.of("luxury watches", "eyewear"));
    private static final CompanyRow AJMAL = row("ajmal", "Ajmal Watches", "retail", "Qatar", "Doha", 80, null,
            List.of("watch distributor"));
    private static final CompanyRow ACWA = row("acwa", "ACWA Power", "oil & energy", "Saudi Arabia", "Riyadh", 4_000,
            "acwa-power", List.of("power generation", "desalination", "utilities"));
    private static final List<CompanyRow> UNIVERSE = List.of(LULU, LANDMARK, MAF, BARRED, SEDDIQI, RIVOLI, AJMAL,
            ACWA);

    private static final CompanyScope RETAIL_IN_UAE_OR_ATLANTIS = new CompanyScope(List.of("retail"), List.of(),
            List.of(), List.of(UAE, "Atlantis"), List.of(), List.of(), new NumericRange(500L, null), null, List.of(),
            CompanyExclusion.NONE, null);
    private static final CompanyScope RETAIL_IN_UAE = new CompanyScope(List.of("retail"), List.of(), List.of(),
            List.of(UAE), List.of(), List.of(), null, null, List.of(), CompanyExclusion.NONE, null);
    private static final CompanyScope BARRED_OFF_LIMITS = new CompanyScope(List.of(), List.of(), List.of(),
            List.of(), List.of(), List.of(), null, null, List.of("barred"), CompanyExclusion.NONE, null);

    private static final MandateStages FILED = new MandateStages(
            Map.of("lulu", TriageCompanyStatus.SHORTLISTED, "maf", TriageCompanyStatus.IN_UNIVERSE,
                    "seddiqi", TriageCompanyStatus.SHORTLISTED, "rivoli", TriageCompanyStatus.IN_UNIVERSE,
                    "ajmal", TriageCompanyStatus.IN_UNIVERSE, "acwa", TriageCompanyStatus.SHORTLISTED),
            Map.of("damac properties", TriageCompanyStatus.DECLINED));

    private static final CapturedCompanyDetails DAMAC_PAGE = captured("damac-properties", "DAMAC Properties",
            "Real Estate", UAE, 7_038, "A developer.");
    private static final CapturedCompanyDetails IKEA_PAGE = captured("ikea", "IKEA", "Retail", "Sweden", 160_000,
            "Affordable home furnishing.");
    private static final CapturedCompanyDetails KEPT_BOUTIQUE = captured("kept-boutique", "Boutique One", "Retail",
            UAE, 300, "x".repeat(400));

    private static final VendorCompanyRecord SONS_PAGE = vendorPage("seddiqi-sons", "Ahmed Seddiqi & Sons",
            "Retail Luxury Goods and Jewelry", UAE, "Dubai", 950, "Watches since 1950.", List.of("watches"));
    private static final VendorCompanyRecord HOLDING_PAGE = vendorPage("seddiqi-holding", "Seddiqi Holding",
            "Investment Management", UAE, "Dubai", 300, "A family   holding\ncompany.", List.of("investments"));
    private static final VendorCompanyRecord TANAGRA_PAGE = vendorPage("tanagra", "Tanagra", "Retail", UAE, "Dubai",
            300, "Fine watches.", List.of("watches", "luxury watches"));
    private static final VendorCompanyRecord DOHA_TIME_PAGE = vendorPage("doha-time", "Doha Time", "Retail", "Qatar",
            "Doha", 40, "Watch distribution.", List.of("watches"));
    private static final VendorCompanyRecord RIVOLI_CACHED = vendorPage("rivoli-group", "Rivoli Group",
            "Retail Luxury Goods and Jewelry", UAE, "Dubai", 1_800,
            "Rivoli is a leading luxury watch and eyewear retailer in the Middle East.", List.of("watches", "eyewear"));

    private static final TriageCompanyResponse ACWA_FILED = filed("00000000-0000-4000-8000-0000000000c1", "acwa",
            "ACWA Power", "oil & energy");
    private static final TriageCompanyResponse HAND_TYPED_FILED = filed("00000000-0000-4000-8000-0000000000c2",
            null, "Hand-typed Boutique", "retail");
    private static final TriageCompanyResponse ALDAR_FILED = filed("00000000-0000-4000-8000-0000000000c3", null,
            "Aldar Properties", "real estate");
    private static final TriageCompanyResponse LULU_FILED = filed("00000000-0000-4000-8000-0000000000c4", "lulu",
            "Lulu Group International", "retail");

    private static final String LONG_TITLE = """
            Retail and hospitality groups in the United Arab Emirates
            that run global brands locally,\t\tranked by headcount and by how closely they fit this brief""";

    @Autowired private CompanySearchTools searchTools;
    @Autowired private NamedCompanyTools namedCompanyTools;
    @Autowired private CompanyDiscoveryTools discoveryTools;
    @Autowired private SectorTools sectorTools;
    @Autowired private ProposalTools proposalTools;
    @Autowired private CandidateTools candidateTools;
    @Autowired private CompanyDetailTools detailTools;

    @Autowired private ApolloCompanyQueryService market;
    @Autowired private CompanyResearch research;
    @Autowired private SectorTaxonomy taxonomy;
    @Autowired private UniverseFacets facets;
    @Autowired private IndustryAdjacency adjacency;
    @Autowired private StrategyService strategies;
    @Autowired private TriageCompanyReadService triaged;
    @Autowired private CandidateService candidates;
    @Autowired private CandidatePipelineCatalog pipeline;

    private final ObjectMapper json = new ObjectMapper();
    private final List<CandidateListCriteria> listed = new CopyOnWriteArrayList<>();
    private final List<ToolScenario> scenarios = new ArrayList<>();
    private Map<String, ToolCallback> tools;

    @BeforeEach
    void aFixedUniverseAndMandate() {
        tools = Arrays.stream(ToolCallbacks.from(searchTools, namedCompanyTools, discoveryTools, sectorTools,
                        proposalTools, candidateTools, detailTools))
                .collect(Collectors.toMap(tool -> tool.getToolDefinition().name(), Function.identity()));

        when(strategies.scopeOf(WORKSPACE, PROJECT)).thenReturn(BARRED_OFF_LIMITS);
        when(triaged.stagesOf(eq(WORKSPACE), eq(PROJECT), any(), any())).thenReturn(FILED);
        when(market.byAccountIds(any())).thenAnswer(call -> {
            List<String> asked = call.getArgument(0);
            return UNIVERSE.stream().filter(row -> asked.contains(row.apolloAccountId())).toList();
        });

        when(market.count(RETAIL_IN_UAE_OR_ATLANTIS)).thenReturn(342L);
        when(market.search(RETAIL_IN_UAE_OR_ATLANTIS, CompanySortField.EMPLOYEES, SortDirection.DESC, 0, 25))
                .thenReturn(List.of(LULU, LANDMARK));
        when(market.count(RETAIL_IN_UAE)).thenReturn(2L);
        when(market.search(RETAIL_IN_UAE, CompanySortField.EMPLOYEES, SortDirection.DESC, 0, 25))
                .thenReturn(List.of(LULU, LANDMARK));
        when(adjacency.neighboursOf("retail")).thenReturn(List.of("hospitality", "Retail", "consumer goods"));
        when(adjacency.neighboursOf("Retail")).thenReturn(List.of("hospitality", "consumer goods", "wholesale"));
        when(facets.sectorGroups()).thenReturn(List.of(
                new SectorGroup("Consumer", List.of(new FacetCount("retail", "Retail", 1_200)))));
        when(facets.countries(250)).thenReturn(List.of(new ScopeBreakdown(UAE, 9_000),
                new ScopeBreakdown("Qatar", 2_100)));
        when(facets.marketSegments()).thenReturn(List.of(new FacetCount("b2c", "B2C", 4_000)));
        when(facets.employeeBands()).thenReturn(List.of(new FacetCount("1001-5000", "1,001-5,000", 800)));
        when(facets.revenueBands()).thenReturn(List.of(new FacetCount("100m-500m", "$100M-$500M", 300)));

        when(market.largestNamed("Majid Al Futtaim", UAE, 0)).thenReturn(Optional.of(MAF));
        when(market.largestNamed("Barred Co", UAE, 0)).thenReturn(Optional.of(BARRED));
        when(research.byName(anyString(), eq("UAE"), any())).thenAnswer(call -> {
            call.getArgument(2, VendorSearchAllowance.class).take();
            return "DAMAC Properties".equals(call.getArgument(0)) ? Optional.of(DAMAC_PAGE) : Optional.empty();
        });
        when(research.byNameAnywhere(anyString(), any())).thenAnswer(call -> {
            call.getArgument(1, VendorSearchAllowance.class).take();
            return "IKEA".equals(call.getArgument(0)) ? Optional.of(IKEA_PAGE) : Optional.empty();
        });

        when(research.pagesNamed(eq("Seddiqi"), eq("UAE"), any())).thenAnswer(call -> {
            call.getArgument(2, VendorSearchAllowance.class).take();
            return List.of(SONS_PAGE, HOLDING_PAGE);
        });
        when(market.matchEmployer("seddiqi-sons", "Ahmed Seddiqi & Sons")).thenReturn(Optional.of(SEDDIQI));
        when(market.distinctiveKeywords(anyList(), anyInt())).thenAnswer(call -> {
            List<String> keywords = call.getArgument(0);
            int limit = call.getArgument(1);
            return keywords.stream().filter(NICHE::contains).limit(limit).toList();
        });
        when(taxonomy.sectorOf("luxury goods & jewelry")).thenReturn(RETAIL_SECTOR);
        when(market.similarTo(any())).thenAnswer(call -> {
            SimilarityScope scope = call.getArgument(0);
            if (scope.countries().equals(List.of("Qatar"))) {
                return List.of(new ScoredCompanyRow(AJMAL, 8, List.of("watch distributor")));
            }
            return scope.countries().equals(List.of(UAE)) && Long.valueOf(95L).equals(scope.minEmployees())
                    ? List.of(new ScoredCompanyRow(RIVOLI, 12, List.of("luxury watches", "watch retail")))
                    : List.of();
        });
        when(research.isEnabled()).thenReturn(true);
        when(research.byActivity(any(), any())).thenAnswer(call -> {
            CompanyActivityQuery query = call.getArgument(0);
            VendorSearchAllowance allowance = call.getArgument(1);
            List<VendorCompanyRecord> pages = query.countryCodes().contains("QA") ? List.of(DOHA_TIME_PAGE)
                    : query.countryCodes().contains("AE") && !query.industries().isEmpty() ? List.of(TANAGRA_PAGE)
                    : List.of();
            pages.forEach(page -> allowance.take());
            return pages;
        });
        when(market.keywordSuggestions("watch", 40, 2)).thenReturn(List.of(
                new FacetCount("watches", "watches", 112), new FacetCount("watch retail", "watch retail", 30)));
        when(market.keywordSuggestions("distributor", 40, 2)).thenReturn(List.of(
                new FacetCount("watch distributor", "watch distributor", 4)));

        when(market.nicheKeywordCounts(any())).thenReturn(Map.of("power generation", 30L, "desalination", 12L,
                "luxury watches", 40L));
        when(research.heldRecordsOf(any())).thenAnswer(call -> {
            Collection<String> slugs = call.getArgument(0);
            return slugs.stream().filter(RIVOLI_CACHED.linkedinSlug()::equals)
                    .collect(Collectors.toMap(Function.identity(), slug -> RIVOLI_CACHED));
        });
        when(triaged.listAllOfStage(WORKSPACE, PROJECT, TriageCompanyStatus.SHORTLISTED, TriageCompanyFilters.none(),
                100, ProjectAudience.STAFF))
                .thenReturn(new TriageCompaniesResponse(List.of(ACWA_FILED, HAND_TYPED_FILED), 140, 0, 100, null));

        CandidateStatusDefinition contacted = mock(CandidateStatusDefinition.class);
        when(contacted.getStatusKey()).thenReturn("contacted");
        when(pipeline.catalogOf(WORKSPACE)).thenReturn(new PipelineCatalog(List.of(), List.of(contacted)));
        when(triaged.named(WORKSPACE, PROJECT, "Aldar", 50)).thenReturn(
                new TriageCompanyMatches(List.of(ALDAR_FILED), 1));
        CandidateResponse fatima = executive(FATIMA, "Fatima Al Mazrouei", "Group CFO", "Aldar Properties");
        when(candidates.list(eq(WORKSPACE), eq(PROJECT), any(), eq(ProjectAudience.STAFF))).thenAnswer(call -> {
            CandidateListCriteria criteria = call.getArgument(2);
            listed.add(criteria);
            return new CandidatesResponse(List.of(fatima), criteria.nameQuery() == null ? 26 : 1, criteria.page(),
                    criteria.size());
        });
        when(candidates.dossierOf(WORKSPACE, PROJECT, FATIMA)).thenReturn(Optional.of(dossier("Fatima Al Mazrouei")));
        when(candidates.dossierOf(WORKSPACE, PROJECT, NAMELESS)).thenReturn(Optional.of(dossier(null)));
        when(candidates.dossierOf(WORKSPACE, PROJECT, RESTRICTED))
                .thenThrow(new ApiException(ErrorCode.PERSON_PROCESSING_RESTRICTED));
        when(candidates.companiesWithExecutivesOf(WORKSPACE, PROJECT)).thenReturn(Set.of(ALDAR_FILED.id()));
        when(triaged.ofStageExcluding(WORKSPACE, PROJECT, TriageCompanyStatus.IN_UNIVERSE, Set.of(ALDAR_FILED.id()),
                25)).thenReturn(new TriageCompanyMatches(List.of(LULU_FILED), 40));
        when(triaged.countOfStage(WORKSPACE, PROJECT, TriageCompanyStatus.IN_UNIVERSE)).thenReturn(41L);
    }

    @Test
    @DisplayName("every reading tool answers, reports its steps and keeps what it found as recorded")
    void everyToolTellsTheSameStory() throws Exception {
        ToolScenario search = scenario("searchCompanyUniverse: two countries, one unrecognised, an industry "
                + "with neighbours, a floor on staff");
        JsonNode matches = search.call("searchCompanyUniverse", """
                {"countries":["UAE"," Atlantis "],"industries":["Retail"],"minEmployees":500}""");
        assertThat(matches.get("matched").asLong()).isEqualTo(342);
        assertThat(matches.get("showing").asInt()).isEqualTo(2);
        assertThat(texts(matches.get("adjacentIndustries"))).containsExactly("hospitality", "consumer goods");
        assertThat(texts(matches.get("unrecognisedSpellings"))).containsExactly("Atlantis");
        assertThat(search.recorder.foundAccountIds()).containsExactly("lulu", "landmark");
        assertThat(search.events).last().asString().endsWith("1 already in the mandate");

        ToolScenario vocabulary = scenario("describeMarket");
        JsonNode shape = vocabulary.call("describeMarket", "{}");
        assertThat(shape.get("countries").size()).isEqualTo(2);
        assertThat(vocabulary.events).containsExactly("start #0 Checking how countries and industries are spelled",
                "finish #0 Checking how countries and industries are spelled — null");

        ToolScenario padded = scenario("adjacentIndustries: a padded industry with neighbours");
        assertThat(padded.call("adjacentIndustries", "{\"industry\":\" Retail \"}").get("adjacent").size())
                .isEqualTo(3);
        ToolScenario unknown = scenario("adjacentIndustries: an industry nobody lists");
        unknown.call("adjacentIndustries", "{\"industry\":\"Nonsense\"}");
        assertThat(unknown.events).last().asString().endsWith("— None listed");

        ToolScenario names = scenario("lookUpCompaniesByName: a local operator, a researched page, an off-limits "
                + "company, one nobody can verify and a global brand; then a second lookup in the same answer");
        JsonNode looked = names.call("lookUpCompaniesByName", """
                {"companies":[{"name":"Carrefour","localOperator":"Majid Al Futtaim"},{"name":"DAMAC Properties"},\
                {"name":"Barred Co"},{"name":"Ghost Trading"},{"name":"IKEA","localOperator":" "}],"country":"UAE"}""");
        assertThat(texts(looked.get("companies"), "status"))
                .containsExactly("UNIVERSE", "RESEARCHED", "OFF_LIMITS", "UNVERIFIED", "RESEARCHED");
        assertThat(looked.at("/companies/4/global").asBoolean()).isTrue();
        assertThat(names.recorder.operatedBrands()).containsExactly(Map.entry("maf", "Carrefour"));
        assertThat(names.recorder.researched()).containsOnlyKeys("damac-properties", "ikea");
        assertThat(names.recorder.vendorSearches()).isPositive();
        int eventsBefore = names.events.size();
        JsonNode again = names.call("lookUpCompaniesByName", """
                {"companies":[{"name":"Lulu"}],"country":"UAE"}""");
        assertThat(again.get("note").asString()).startsWith("Names were already looked up");
        assertThat(names.events).hasSize(eventsBefore);

        ToolScenario blank = scenario("identifyCompany: a blank name");
        assertThat(blank.call("identifyCompany", "{\"name\":\"  \"}").get("matches").asString()).isEqualTo("NONE");
        assertThat(blank.events).last().asString().endsWith("Identifying the company — No name given");
        ToolScenario namesakes = scenario("identifyCompany: two namesakes found on LinkedIn");
        JsonNode identified = namesakes.call("identifyCompany", "{\"name\":\"Seddiqi\",\"country\":\"UAE\"}");
        assertThat(identified.get("matches").asString()).isEqualTo("SEVERAL");
        assertThat(namesakes.recorder.vendorSearches()).isPositive();

        ToolScenario noAnchor = scenario("findSimilarCompanies: an id nobody has");
        assertThat(noAnchor.call("findSimilarCompanies", "{\"companyId\":\"nobody\"}").get("note").asString())
                .startsWith("No company has that id");
        assertThat(noAnchor.events).isEmpty();
        ToolScenario similar = scenario("findSimilarCompanies: a database anchor, a row and a LinkedIn page, "
                + "criteria loosened, still short");
        JsonNode peers = similar.call("findSimilarCompanies", "{\"companyId\":\"seddiqi\"}");
        assertThat(texts(peers.get("companies"), "companyName")).containsExactly("Rivoli Group", "Tanagra");
        assertThat(peers.get("loosened").size()).isPositive();
        assertThat(peers.get("shortOf").asInt()).isPositive();
        assertThat(similar.recorder.foundAccountIds()).containsExactly("rivoli");
        assertThat(similar.recorder.researched()).containsOnlyKeys("tanagra");

        ToolScenario activity = scenario("searchCompaniesByActivity: watch distributors in Qatar");
        JsonNode byActivity = activity.call("searchCompaniesByActivity", """
                {"words":["watch","distributor"],"countries":["Qatar"]}""");
        assertThat(texts(byActivity.get("companies"), "companyName")).containsExactly("Ajmal Watches", "Doha Time");
        assertThat(activity.recorder.foundAccountIds()).containsExactly("ajmal");
        assertThat(activity.recorder.researched()).containsOnlyKeys("doha-time");

        ToolScenario details = scenario("readCompanyDetails: a database row, a page an earlier answer kept, a "
                + "page in the vendor cache and a key nobody knows");
        details.recorder.remember("kept-boutique", KEPT_BOUTIQUE);
        JsonNode read = details.call("readCompanyDetails", """
                {"keys":[" acwa ","kept-boutique","rivoli-group","nobody-knows","acwa"]}""");
        assertThat(texts(read.get("companies"), "companyName"))
                .containsExactly("ACWA Power", "Boutique One", "Rivoli Group");
        assertThat(texts(read.get("notFound"))).containsExactly("nobody-knows");

        ToolScenario stage = scenario("listMandateCompanies: a stage holding more than one read takes");
        JsonNode shortlist = stage.call("listMandateCompanies", "{\"stage\":\"shortlisted\"}");
        assertThat(shortlist.get("total").asLong()).isGreaterThan(shortlist.get("companies").size());

        ToolScenario atCompany = scenario("listMappedExecutives: by company, status and page");
        atCompany.call("listMappedExecutives", """
                {"companyName":" Aldar ","status":"contacted","page":2}""");
        assertThat(listed.getLast()).satisfies(criteria -> {
            assertThat(criteria.triageCompanyIds()).containsExactly(ALDAR_FILED.id());
            assertThat(criteria.status()).isEqualTo("contacted");
            assertThat(criteria.page()).isEqualTo(2);
        });
        ToolScenario byName = scenario("listMappedExecutives: by the executive's name");
        byName.call("listMappedExecutives", "{\"executiveName\":\"Fatima\"}");
        assertThat(listed.getLast().nameQuery()).isEqualTo("Fatima");

        ToolScenario profile = scenario("readExecutiveProfile: found");
        assertThat(profile.call("readExecutiveProfile", "{\"candidateId\":\"" + FATIMA + "\"}").get("fullName")
                .asString()).isEqualTo("Fatima Al Mazrouei");
        ToolScenario notAnId = scenario("readExecutiveProfile: not an id");
        assertThat(notAnId.call("readExecutiveProfile", "{\"candidateId\":\"not-a-uuid\"}").isNull()).isTrue();
        assertThat(notAnId.events).last().asString().endsWith("— Not found on this mandate");
        ToolScenario nameless = scenario("readExecutiveProfile: a profile with no name");
        nameless.call("readExecutiveProfile", "{\"candidateId\":\"" + NAMELESS + "\"}");
        assertThat(nameless.recorder.steps()).singleElement().satisfies(step -> assertThat(step.detail()).isNull());
        ToolScenario restricted = scenario("readExecutiveProfile: processing restricted");
        assertThat(restricted.call("readExecutiveProfile", "{\"candidateId\":\"" + RESTRICTED + "\"}").isNull())
                .isTrue();
        assertThat(restricted.events).last().asString().endsWith("— Processing restricted");

        ToolScenario unmapped = scenario("companiesWithoutExecutives");
        assertThat(unmapped.call("companiesWithoutExecutives", "{}").get("unmapped").asLong()).isEqualTo(40);

        ToolScenario card = scenario("proposeCompanies: filed, new, off limits, researched here, unknown and "
                + "operated, under a long title on several lines");
        card.recorder.researched("damac-properties", DAMAC_PAGE);
        card.recorder.operates("maf", "Carrefour");
        ObjectNode cardArgs = json.createObjectNode().put("title", LONG_TITLE);
        ArrayNode cardKeys = cardArgs.putArray("companyIds");
        List.of("lulu", "landmark", "barred", "damac-properties", "ghost", "maf").forEach(cardKeys::add);
        JsonNode carded = card.call("proposeCompanies", json.writeValueAsString(cardArgs));
        assertThat(carded.get("suggested").asInt()).isEqualTo(4);
        assertThat(carded.get("alreadyInMandate").asInt()).isEqualTo(3);
        assertThat(carded.get("leftOut").asInt()).isEqualTo(2);
        AssistantProposal proposed = card.recorder.proposal();
        assertThat(LONG_TITLE.replaceAll("\\s+", " ")).hasSizeGreaterThan(120);
        assertThat(proposed.title()).hasSizeLessThanOrEqualTo(120).doesNotContain("\n", "\t");
        assertThat(proposed.companies()).anySatisfy(company -> assertThat(company.operates()).isEqualTo("Carrefour"));
        assertThat(proposed.researched()).containsOnlyKeys("damac-properties");

        ToolScenario unproposed = scenario("searchCompanyUniverse, then the card made from what it found");
        unproposed.call("searchCompanyUniverse", """
                {"countries":["United Arab Emirates"],"industries":["retail"]}""");
        assertThat(unproposed.recorder.proposal()).isNull();
        unproposed.proposeWhatWasFound();
        assertThat(unproposed.recorder.proposal().title()).isEqualTo("Companies found");
        assertThat(unproposed.recorder.proposal().companies()).hasSize(2);

        ArrayNode story = json.createArrayNode();
        scenarios.forEach(scenario -> story.add(scenario.toJson()));
        assertGolden(json.writerWithDefaultPrettyPrinter().writeValueAsString(story) + "\n");
    }

    private ToolScenario scenario(String name) {
        ToolScenario scenario = new ToolScenario(name);
        scenarios.add(scenario);
        return scenario;
    }

    private static AssistantToolContext contextOf(TurnRecorder recorder) {
        return new AssistantToolContext(USER, WORKSPACE, PROJECT, recorder);
    }

    private static void assertGolden(String actual) throws Exception {
        if (Boolean.getBoolean("golden.record")) {
            assertThat(System.getenv("CI")).as("recording the behaviour golden is refused under CI").isNull();
            Files.createDirectories(GOLDEN.getParent());
            Files.writeString(GOLDEN, actual, StandardCharsets.UTF_8);
            return;
        }
        assertThat(GOLDEN).as("no recording; run with -Dgolden.record=true").exists();
        assertThat(actual).as("what the assistant's tools do drifted from %s", GOLDEN.getFileName())
                .isEqualTo(Files.readString(GOLDEN, StandardCharsets.UTF_8));
    }

    /** apps/api, found from target/test-classes so an IDE started anywhere reads the same file. */
    private static Path moduleRoot() {
        try {
            return Path.of(AssistantToolBehaviourTest.class.getProtectionDomain().getCodeSource().getLocation()
                    .toURI()).getParent().getParent();
        } catch (URISyntaxException unreadable) {
            throw new IllegalStateException(unreadable);
        }
    }

    private static List<String> texts(JsonNode array) {
        return array.valueStream().map(JsonNode::asString).toList();
    }

    private static List<String> texts(JsonNode array, String field) {
        return array.valueStream().map(element -> element.get(field).asString()).toList();
    }

    private static JsonNode sortKeys(JsonNode node) {
        if (node.isObject()) {
            Map<String, JsonNode> fields = new TreeMap<>();
            node.properties().forEach(field -> fields.put(field.getKey(), sortKeys(field.getValue())));
            ObjectNode sorted = JsonNodeFactory.instance.objectNode();
            fields.forEach(sorted::set);
            return sorted;
        }
        if (node.isArray()) {
            ArrayNode sorted = JsonNodeFactory.instance.arrayNode();
            node.forEach(element -> sorted.add(sortKeys(element)));
            return sorted;
        }
        return node;
    }

    private static CompanyRow row(String id, String name, String industry, String country, String city,
                                  int employees, String linkedinSlug, List<String> keywords) {
        return new CompanyRow(id, name, industry, country, city, employees, null, "https://" + id + ".example",
                "https://logos.example/" + id, name + " is a company in " + city + ".", 1990,
                linkedinSlug == null ? null : "http://www.linkedin.com/company/" + linkedinSlug, null, null, null,
                null, null, null, null, null, null, null, null, keywords, List.of(), List.of(), List.of());
    }

    private static CapturedCompanyDetails captured(String slug, String name, String industry, String country,
                                                   int employees, String about) {
        return new CapturedCompanyDetails(name, industry, country, "Dubai", employees, null,
                "https://" + slug + ".example", "https://www.linkedin.com/company/" + slug, 2002, about,
                "https://logos.example/" + slug, null, null);
    }

    private static VendorCompanyRecord vendorPage(String slug, String name, String industry, String country,
                                                  String city, int employees, String about, List<String> keywords) {
        return new VendorCompanyRecord(slug, name, industry, country, city, employees, null,
                "https://www.linkedin.com/company/" + slug, 1990, about, null, keywords, "{}");
    }

    private static TriageCompanyResponse filed(String id, String apolloAccountId, String name, String industry) {
        return new TriageCompanyResponse(UUID.fromString(id), apolloAccountId, "manual", "shortlisted", null, false,
                name, industry, UAE, "Dubai", 500, null, null, null, 2001, "Filed by hand.", null, null, Map.of(),
                Instant.EPOCH, null, null, null);
    }

    private static CandidateResponse executive(UUID id, String fullName, String title, String companyName) {
        CandidateResponse candidate = mock(CandidateResponse.class);
        when(candidate.id()).thenReturn(id);
        when(candidate.fullName()).thenReturn(fullName);
        when(candidate.title()).thenReturn(title);
        when(candidate.companyName()).thenReturn(companyName);
        when(candidate.seniority()).thenReturn("C-level");
        when(candidate.status()).thenReturn("contacted");
        when(candidate.locationCity()).thenReturn("Abu Dhabi");
        when(candidate.locationCountry()).thenReturn(UAE);
        when(candidate.yearsExperience()).thenReturn(18);
        return candidate;
    }

    private static CandidateDossier dossier(String fullName) {
        return new CandidateDossier(fullName, "Group CFO", "Aldar Properties", "Abu Dhabi", UAE,
                "https://www.linkedin.com/in/fatima-example", "Finance leader.", List.of(), List.of(),
                List.of("IFRS"), List.of("Arabic", "English"), Set.of());
    }

    /** One scenario's own recorder, and everything it heard in the order it heard it. */
    private final class ToolScenario {

        private final String name;
        private final List<String> events = Collections.synchronizedList(new ArrayList<>());
        private final TurnRecorder recorder = new TurnRecorder(this::heardStep, this::heardCard);
        private final AssistantToolContext context = contextOf(recorder);
        private final ArrayNode calls = json.createArrayNode();

        private ToolScenario(String name) {
            this.name = name;
        }

        JsonNode call(String tool, String args) {
            String result = tools.get(tool).call(args, new ToolContext(context.asMap()));
            ObjectNode call = calls.addObject();
            call.put("tool", tool);
            call.put("args", args);
            call.put("result", result);
            return json.readTree(result);
        }

        void proposeWhatWasFound() {
            calls.addObject().put("call", "proposeWhatWasFound");
            proposalTools.proposeWhatWasFound(context);
        }

        private void heardStep(AssistantStepEvent step) {
            events.add(step.done()
                    ? "finish #" + step.index() + " " + step.label() + " — " + step.detail()
                    : "start #" + step.index() + " " + step.label());
        }

        private void heardCard(AssistantProposal card) {
            events.add("card " + card.title() + ": " + card.companies().stream()
                    .map(company -> company.key() + (company.stage() == null ? "" : "[" + company.stage() + "]"))
                    .collect(Collectors.joining(", ")));
        }

        ObjectNode toJson() {
            ObjectNode scenario = json.createObjectNode();
            scenario.put("scenario", name);
            scenario.set("calls", calls);
            ArrayNode heard = scenario.putArray("events");
            events.forEach(heard::add);
            ArrayNode found = scenario.putArray("foundAccountIds");
            recorder.foundAccountIds().forEach(found::add);
            ObjectNode researched = scenario.putObject("researched");
            recorder.researched().forEach((slug, page) -> researched.set(slug, sortKeys(json.valueToTree(page))));
            ObjectNode operated = scenario.putObject("operatedBrands");
            recorder.operatedBrands().forEach(operated::put);
            scenario.put("vendorSearches", recorder.vendorSearches());
            if (recorder.proposal() != null) {
                scenario.set("proposal", sortKeys(json.valueToTree(recorder.proposal())));
            }
            return scenario;
        }
    }

    /** Every reading tool's real bean over mocked services; writes stay off, so the change tools are not built. */
    @Configuration
    @ComponentScan(basePackages = {"app.lightmove.api.assistant.tool", "app.lightmove.api.universe"})
    static class Config {

        @Bean
        ApolloCompanyQueryService apolloCompanyQueryService() {
            return mock(ApolloCompanyQueryService.class);
        }

        @Bean
        CompanyResearch companyResearch() {
            return mock(CompanyResearch.class);
        }

        @Bean
        SectorTaxonomy sectorTaxonomy() {
            return mock(SectorTaxonomy.class);
        }

        @Bean
        UniverseFacets universeFacets() {
            return mock(UniverseFacets.class);
        }

        @Bean
        IndustryAdjacency industryAdjacency() {
            return mock(IndustryAdjacency.class);
        }

        @Bean
        StrategyService strategyService() {
            return mock(StrategyService.class);
        }

        @Bean
        TriageCompanyReadService triageCompanyReadService() {
            return mock(TriageCompanyReadService.class);
        }

        @Bean
        CandidateService candidateService() {
            return mock(CandidateService.class);
        }

        @Bean
        CandidatePipelineCatalog candidatePipelineCatalog() {
            return mock(CandidatePipelineCatalog.class);
        }

        @Bean
        PositionService positionService() {
            return mock(PositionService.class);
        }

        @Bean
        LightMoveProperties lightMoveProperties() {
            LightMoveProperties properties = mock(LightMoveProperties.class);
            when(properties.assistant()).thenReturn(new AssistantSettings("gemini-2.5-flash", 0.2, 512, 12, 25, 250,
                    4, 10, 3, Duration.ofSeconds(5), 15, Duration.ofSeconds(150), 4, Duration.ofSeconds(12), false,
                    true));
            return properties;
        }
    }
}
