package app.lightmove.api.report.service;

import static app.lightmove.api.report.service.ReportFixtures.capped;
import static app.lightmove.api.report.service.ReportFixtures.company;
import static app.lightmove.api.report.service.ReportFixtures.executive;
import static app.lightmove.api.report.service.ReportFixtures.sources;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.lightmove.api.candidate.constant.Gender;
import app.lightmove.api.candidate.constant.LocalNational;
import app.lightmove.api.candidate.model.PersonDemographics;
import app.lightmove.api.core.config.ReportSettings;
import app.lightmove.api.geocoding.model.GeocodingResult;
import app.lightmove.api.geocoding.service.GeocodingService;
import app.lightmove.api.report.dto.BreakdownDto;
import app.lightmove.api.report.dto.MarketCellDto;
import app.lightmove.api.report.dto.MarketShapeDto;
import app.lightmove.api.report.dto.MarketSliceDto;
import app.lightmove.api.report.dto.TalentHubDto;
import app.lightmove.api.report.model.ExecutiveRow;
import app.lightmove.api.triagecompany.dto.TriageCompanyResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Chapter two past its caps: two sectors, two hubs, one employer per hub and one executive per slice. */
class MarketShapeReporterTest {

    private static final ReportSettings TIGHT = new ReportSettings(2000, 5000, 2, 2, 9, 1, 1, 250);

    private final TriageCompanyResponse retailer = company("Retail Co", "retail");
    private final TriageCompanyResponse secondRetailer = company("Second Retail Co", "retail");
    private final TriageCompanyResponse maker = company("Fmcg Co", "consumer goods");
    private final TriageCompanyResponse farm = company("Farm Co", "farming");
    private final TriageCompanyResponse mystery = company("Mystery Co", null);
    private final TriageCompanyResponse secondMystery = company("Mystery Two", null);

    private MarketShapeDto market;

    @BeforeEach
    void report() {
        GeocodingService geocoding = mock(GeocodingService.class);
        when(geocoding.resolve(any())).thenReturn(new GeocodingResult(Map.of(), 0));
        market = new MarketShapeReporter(capped(TIGHT), geocoding).report(sources(
                List.of(retailer, secondRetailer, maker, farm, mystery, secondMystery),
                List.of(person("R One", retailer, "C-Suite", "United Arab Emirates"),
                        person("R Two", secondRetailer, "C-Suite", "United Arab Emirates"),
                        person("R Three", retailer, "N-1", "United Arab Emirates"),
                        person("F One", maker, "C-Suite", "Saudi Arabia"),
                        person("F Two", maker, "C-Suite", "Saudi Arabia"),
                        person("G One", farm, "C-Suite", "Kuwait"),
                        person("M One", mystery, "C-Suite", "Oman"))));
    }

    @Test
    @DisplayName("sectors past the cap share one Other column, and their executives are counted in it")
    void sectorTailFoldsIntoOther() {
        assertThat(market.sectors()).containsExactly("retail", "consumer goods", "Other");
        assertThat(market.cells()).contains(
                new MarketCellDto("retail", "C-Suite", 2),
                new MarketCellDto("retail", "N-1", 1),
                new MarketCellDto("consumer goods", "C-Suite", 2),
                new MarketCellDto("Other", "C-Suite", 1));
        assertThat(market.withoutSector()).isEqualTo(1);
    }

    @Test
    @DisplayName("a slice lists a capped number of its executives while its cell still counts them all")
    void sliceRosterIsCapped() {
        MarketSliceDto retailChiefs = market.slices().stream()
                .filter(slice -> slice.sector().equals("retail") && slice.level().equals("C-Suite"))
                .findFirst().orElseThrow();

        assertThat(retailChiefs.executives()).hasSize(1);
        assertThat(retailChiefs.companies()).containsExactly("Retail Co", "Second Retail Co");
    }

    @Test
    @DisplayName("hubs past the cap are totalled as elsewhere, and a hub names a capped number of employers")
    void hubTailIsCountedElsewhere() {
        assertThat(market.hubs()).extracting(TalentHubDto::country)
                .containsExactly("United Arab Emirates", "Saudi Arabia");
        assertThat(market.hubs().get(0).count()).isEqualTo(3);
        assertThat(market.hubs().get(0).employers()).containsExactly("Retail Co");
        assertThat(market.elsewhere()).isEqualTo(2);
        assertThat(market.unlocated()).isZero();
    }

    @Test
    @DisplayName("companies with no industry and the sectors past the cap are one Other row, never two")
    void companiesBySectorHasOneOther() {
        assertThat(market.companiesBySector()).containsExactly(
                new BreakdownDto("retail", 2),
                new BreakdownDto("Other", 4));
    }

    @Test
    @DisplayName("a hub's female share needs every level inside it to clear the rule, the levels' splits being public")
    void aHubShareNeedsEveryLevelInsideItToClearTheRule() {
        List<ExecutiveRow> rows = new ArrayList<>();
        rows.addAll(gendered(3, Gender.FEMALE, "N-2", "United Arab Emirates"));
        rows.add(gendered(1, Gender.FEMALE, "N-1", "United Arab Emirates").getFirst());
        rows.addAll(gendered(3, Gender.MALE, "N-1", "Saudi Arabia"));
        rows.addAll(gendered(2, Gender.FEMALE, "N-1", "Saudi Arabia"));
        MarketShapeDto shape = wide(rows);

        // N-2 is three women, all in the UAE, so a hub count of four would name its one N-1 as a woman.
        TalentHubDto uae = hub(shape, "United Arab Emirates");
        assertThat(uae.female()).isNull();
        assertThat(uae.recordedGender()).isNull();
        assertThat(hub(shape, "Saudi Arabia").female()).isNull();
    }

    @Test
    @DisplayName("what the shown hubs leave must clear the rule too, or the levels less the hubs would give it back")
    void theHubsLeftOutMustClearTheRuleTogether() {
        List<ExecutiveRow> rows = new ArrayList<>();
        rows.addAll(gendered(3, Gender.FEMALE, "N-1", "United Arab Emirates"));
        rows.addAll(gendered(3, Gender.MALE, "N-1", "Saudi Arabia"));
        rows.addAll(gendered(3, Gender.FEMALE, "N-1", "Bahrain"));
        rows.addAll(gendered(1, Gender.FEMALE, "N-1", "Oman"));
        MarketShapeDto shape = wide(rows);

        assertThat(hub(shape, "United Arab Emirates").female()).isEqualTo(3);
        assertThat(hub(shape, "Saudi Arabia").female()).isZero();
        assertThat(hub(shape, "Oman").female()).isNull();
        assertThat(hub(shape, "Bahrain").female()).as("held back with Oman, so the two are only ever seen together")
                .isNull();
        int levelFemale = 7;
        int shownFemale = shape.hubs().stream().filter(hub -> hub.female() != null)
                .mapToInt(TalentHubDto::female).sum();
        assertThat(levelFemale - shownFemale).as("N-1's women less the shown hubs' is a group, never Oman's one")
                .isGreaterThanOrEqualTo(SmallGroups.SMALLEST_SHOWN);
    }

    @Test
    @DisplayName("a hub counts nobody whose level chapter four holds back, so no hub figure gives that level away")
    void aHubCountsNobodyAtAHeldBackLevel() {
        List<ExecutiveRow> rows = new ArrayList<>();
        rows.addAll(gendered(3, Gender.MALE, "N-1", "United Arab Emirates"));
        rows.addAll(gendered(3, Gender.FEMALE, "N-1", "Saudi Arabia"));
        rows.addAll(gendered(1, Gender.FEMALE, "Board", "United Arab Emirates"));
        MarketShapeDto shape = wide(rows);

        TalentHubDto uae = hub(shape, "United Arab Emirates");
        assertThat(uae.count()).isEqualTo(4);
        assertThat(uae.female()).as("the Board member, held back in chapter four, counts in no share").isZero();
        assertThat(uae.recordedGender()).isEqualTo(3);
    }

    @Test
    @DisplayName("a hub's GCC share follows the same rule, the not confirmed a cell of their own")
    void aHubGccShareFollowsTheRule() {
        List<ExecutiveRow> rows = new ArrayList<>();
        rows.addAll(confirmed(3, LocalNational.UAE_NATIONAL, "United Arab Emirates"));
        rows.addAll(confirmed(1, null, "United Arab Emirates"));
        rows.addAll(confirmed(3, LocalNational.NOT_LOCAL_NATIONAL, "Saudi Arabia"));
        rows.addAll(confirmed(2, null, "Saudi Arabia"));
        MarketShapeDto shape = wide(rows);

        assertThat(hub(shape, "United Arab Emirates").gccNationals()).isNull();
        assertThat(hub(shape, "United Arab Emirates").localNationalConfirmed()).isNull();
        assertThat(hub(shape, "Saudi Arabia").gccNationals()).isNull();

        List<ExecutiveRow> clear = new ArrayList<>(confirmed(3, LocalNational.UAE_NATIONAL, "United Arab Emirates"));
        clear.addAll(confirmed(3, LocalNational.KSA_NATIONAL, "Saudi Arabia"));
        clear.addAll(confirmed(3, LocalNational.NOT_LOCAL_NATIONAL, "Saudi Arabia"));
        TalentHubDto saudi = hub(wide(clear), "Saudi Arabia");
        assertThat(saudi.gccNationals()).isEqualTo(3);
        assertThat(saudi.localNationalConfirmed()).isEqualTo(6);
    }

    private static MarketShapeDto wide(List<ExecutiveRow> rows) {
        GeocodingService geocoding = mock(GeocodingService.class);
        when(geocoding.resolve(any())).thenReturn(new GeocodingResult(Map.of(), 0));
        return new MarketShapeReporter(capped(new ReportSettings(2000, 5000, 6, 8, 11, 3, 12, 250)), geocoding)
                .report(sources(List.of(), rows));
    }

    private static TalentHubDto hub(MarketShapeDto shape, String country) {
        return shape.hubs().stream().filter(hub -> hub.country().equals(country)).findFirst().orElseThrow();
    }

    private static List<ExecutiveRow> gendered(int count, Gender gender, String seniority, String country) {
        List<ExecutiveRow> rows = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            rows.add(executive("Someone", null, seniority, country, new PersonDemographics(null, null, gender),
                    Instant.EPOCH));
        }
        return rows;
    }

    private static List<ExecutiveRow> confirmed(int count, LocalNational status, String country) {
        List<ExecutiveRow> rows = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            rows.add(executive("Someone", null, "N-1", country, new PersonDemographics(status, null, null),
                    Instant.EPOCH));
        }
        return rows;
    }

    private static ExecutiveRow person(String name, TriageCompanyResponse company, String seniority,
                                       String country) {
        return executive(name, company, seniority, country, null, Instant.EPOCH);
    }
}
