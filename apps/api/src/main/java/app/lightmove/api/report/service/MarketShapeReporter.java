package app.lightmove.api.report.service;

import app.lightmove.api.candidate.constant.Gender;
import app.lightmove.api.common.constant.Seniority;
import app.lightmove.api.common.location.service.Countries;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.config.ReportSettings;
import app.lightmove.api.geocoding.model.GeoPoint;
import app.lightmove.api.geocoding.model.PlaceKey;
import app.lightmove.api.geocoding.service.GeocodingService;
import app.lightmove.api.report.dto.BreakdownDto;
import app.lightmove.api.report.dto.LevelCountDto;
import app.lightmove.api.report.dto.MapPointDto;
import app.lightmove.api.report.dto.MarketCellDto;
import app.lightmove.api.report.dto.MarketShapeDto;
import app.lightmove.api.report.dto.MarketSliceDto;
import app.lightmove.api.report.dto.SliceExecutiveDto;
import app.lightmove.api.report.dto.TalentHubDto;
import app.lightmove.api.report.model.ExecutiveRow;
import app.lightmove.api.report.model.ReportSources;
import app.lightmove.api.triagecompany.dto.TriageCompanyResponse;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Chapter two: sector (from the company) × seniority (from the executive). <b>A hub is a country</b> — most rows
 * carry no city, and grouping by city reported imprecise markets as empty.
 */
@Component
class MarketShapeReporter {

    private static final String OTHER = ReportVocabulary.OTHER;

    private final ReportSettings caps;
    private final GeocodingService geocoding;

    MarketShapeReporter(LightMoveProperties properties, GeocodingService geocoding) {
        this.caps = properties.report();
        this.geocoding = geocoding;
    }

    MarketShapeDto report(ReportSources sources) {
        List<ExecutiveRow> executives = sources.executives();
        List<String> sectors = leadingSectors(executives);
        List<PlacedExecutive> placed = executives.stream()
                .filter(row -> row.sector().isPresent() && row.seniority() != null)
                .map(row -> new PlacedExecutive(row, sectorLabel(row, sectors), row.seniority()))
                .toList();

        Map<String, Map<Seniority, List<ExecutiveRow>>> byCell = placed.stream()
                .collect(Collectors.groupingBy(PlacedExecutive::sector, Collectors.groupingBy(PlacedExecutive::level,
                        Collectors.mapping(PlacedExecutive::row, Collectors.toList()))));
        List<MarketCellDto> cells = new ArrayList<>();
        List<MarketSliceDto> slices = new ArrayList<>();
        for (String sector : sectors) {
            for (Seniority level : Seniority.values()) {
                List<ExecutiveRow> inCell = byCell.getOrDefault(sector, Map.of()).getOrDefault(level, List.of());
                cells.add(new MarketCellDto(sector, level.value(), inCell.size()));
                if (!inCell.isEmpty()) {
                    slices.add(slice(sector, level, inCell));
                }
            }
        }

        Hubs hubs = hubs(executives, sources.compensation().currency());
        return new MarketShapeDto(sectors, ReportVocabulary.levelTokens(), cells,
                (int) executives.stream().filter(row -> row.sector().isEmpty()).count(),
                (int) executives.stream().filter(row -> row.seniority() == null).count(),
                slices, hubs.leading(), hubs.elsewhere(), hubs.unlocated(), companiesBySector(sources.universe()));
    }

    /** The most-populated sectors, and "Other" for the tail once the cap is passed. */
    private List<String> leadingSectors(List<ExecutiveRow> executives) {
        Tally<String> bySector = new Tally<>();
        executives.forEach(row -> row.sector().ifPresent(bySector::add));
        List<String> leading = new ArrayList<>(bySector.top(caps.maxSectors()));
        if (bySector.outside(leading) > 0 && !leading.contains(OTHER)) {
            leading.add(OTHER);
        }
        return leading;
    }

    private static String sectorLabel(ExecutiveRow row, List<String> sectors) {
        String sector = row.sector().orElseThrow();
        return sectors.contains(sector) ? sector : OTHER;
    }

    private MarketSliceDto slice(String sector, Seniority level, List<ExecutiveRow> inCell) {
        List<SliceExecutiveDto> listed = inCell.stream()
                .limit(caps.maxExecutivesPerSlice())
                .map(row -> new SliceExecutiveDto(row.executive().id(), row.executive().fullName(),
                        row.employerName(), row.executive().status(), row.executive().statusLabel()))
                .toList();
        return new MarketSliceDto(sector, level.value(), employersOf(inCell, Integer.MAX_VALUE), listed);
    }

    private Hubs hubs(List<ExecutiveRow> executives, String currency) {
        Map<String, List<ExecutiveRow>> byCountry = new LinkedHashMap<>();
        Tally<String> headcount = new Tally<>();
        int unlocated = 0;
        for (ExecutiveRow row : executives) {
            String country = countryOf(row);
            if (country == null) {
                unlocated++;
                continue;
            }
            byCountry.computeIfAbsent(country, ignored -> new ArrayList<>()).add(row);
            headcount.add(country);
        }
        List<String> leading = headcount.top(caps.maxHubs());
        DemographicGroups local = DemographicGroups.of(executives, DemographicGroups::localNationalCells);
        DemographicGroups gender = DemographicGroups.of(executives, DemographicGroups::genderCells);
        Set<String> showingGcc = sharesShown(leading, executives, local, DemographicGroups::gccCells);
        Set<String> showingGender = sharesShown(leading, executives, gender, DemographicGroups::genderCells);
        Map<PlaceKey, GeoPoint> points = pointsFor(leading);
        List<TalentHubDto> hubs = leading.stream()
                .map(country -> hub(country, byCountry.get(country), currency, points,
                        showingGcc.contains(country) ? local : null, showingGender.contains(country) ? gender : null))
                .toList();
        return new Hubs(hubs, headcount.outside(leading), unlocated);
    }

    /**
     * The hubs whose share of one background value may be shown. Only executives whose level chapter four shows alone
     * are counted, and a hub needs every level's cell inside it to clear {@link SmallGroups}' rule: with the levels'
     * own splits on the page, a lone VP in a hub of three female directors would otherwise be named. What no shown
     * hub holds — the hubs left out, the tail and the unlocated — must clear it per level too, or the smallest shown
     * hub joins it, since the levels minus the hubs would give it back.
     */
    private static Set<String> sharesShown(List<String> leading, List<ExecutiveRow> executives,
                                           DemographicGroups groups, Function<List<ExecutiveRow>, long[]> cellsOf) {
        List<ExecutiveRow> counted = executives.stream().filter(groups::isInGroupShownAlone).toList();
        Map<String, List<ExecutiveRow>> byHub = counted.stream()
                .filter(row -> countryOf(row) != null)
                .collect(Collectors.groupingBy(MarketShapeReporter::countryOf));
        List<String> shown = new ArrayList<>(leading.stream()
                .filter(country -> clearsEveryLevel(byHub.getOrDefault(country, List.of()), cellsOf))
                .toList());
        while (!shown.isEmpty() && !clearsEveryLevel(counted.stream()
                .filter(row -> !shown.contains(countryOf(row)))
                .toList(), cellsOf)) {
            shown.removeLast();
        }
        return Set.copyOf(shown);
    }

    private static boolean clearsEveryLevel(List<ExecutiveRow> rows, Function<List<ExecutiveRow>, long[]> cellsOf) {
        Map<Optional<Seniority>, List<ExecutiveRow>> byLevel = rows.stream()
                .collect(Collectors.groupingBy(row -> Optional.ofNullable(row.seniority())));
        return byLevel.values().stream().noneMatch(here -> SmallGroups.tooSmallToShow(cellsOf.apply(here)));
    }

    private static String countryOf(ExecutiveRow row) {
        String country = Countries.nameOf(row.executive().locationCountry());
        return country == null || country.isBlank() ? null : country;
    }

    /**
     * Points for the countries the chapter names, and only those: the cache answers most of them for
     * nothing, and a mandate whose places nobody has resolved yet draws the bars without the map
     * rather than spending this read's whole vendor budget on it.
     */
    private Map<PlaceKey, GeoPoint> pointsFor(List<String> countries) {
        Set<PlaceKey> places = countries.stream()
                .map(country -> PlaceKey.of(null, country))
                .flatMap(Optional::stream)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return places.isEmpty() ? Map.of() : geocoding.resolve(places).points();
    }

    /** {@code local} and {@code gender} are null where the hub's share of each is held back. */
    private TalentHubDto hub(String country, List<ExecutiveRow> here, String currency,
                             Map<PlaceKey, GeoPoint> points, DemographicGroups local, DemographicGroups gender) {
        List<LevelCountDto> depth = Arrays.stream(Seniority.values())
                .map(level -> new LevelCountDto(level.value(),
                        (int) here.stream().filter(row -> row.seniority() == level).count()))
                .filter(count -> count.count() > 0)
                .toList();
        int interested = (int) here.stream().filter(ExecutiveRow::isInterestedOrLater).count();
        List<ExecutiveRow> localCounted = local == null ? List.of()
                : here.stream().filter(local::isInGroupShownAlone).toList();
        List<ExecutiveRow> genderCounted = gender == null ? List.of()
                : here.stream().filter(gender::isInGroupShownAlone).toList();
        return new TalentHubDto(country, here.size(), depth,
                employersOf(here, caps.maxEmployersPerHub()), interested,
                local == null ? null : count(localCounted, row -> row.localNational() != null
                        && row.localNational().gcc()),
                local == null ? null : count(localCounted, row -> row.localNational() != null),
                gender == null ? null : count(genderCounted, row -> row.gender() == Gender.FEMALE),
                gender == null ? null : count(genderCounted, row -> row.gender() != null),
                medianPackageOf(here, currency), pointOf(country, points));
    }

    private static int count(List<ExecutiveRow> rows, Predicate<ExecutiveRow> test) {
        return (int) rows.stream().filter(test).count();
    }

    /** The middle disclosed package here, in the brief's currency. Another currency is left out, never converted. */
    private static Long medianPackageOf(List<ExecutiveRow> here, String currency) {
        return Packages.medianOf(here.stream()
                .map(row -> row.executive().compensation())
                .filter(Packages::isDisclosed)
                .filter(compensation -> Packages.isInCurrency(compensation, currency))
                .map(Packages::totalOf)
                .toList());
    }

    private static MapPointDto pointOf(String country, Map<PlaceKey, GeoPoint> points) {
        return PlaceKey.of(null, country)
                .map(points::get)
                .map(point -> new MapPointDto(point.latitude(), point.longitude()))
                .orElse(null);
    }

    private static List<String> employersOf(List<ExecutiveRow> rows, int limit) {
        Tally<String> byEmployer = new Tally<>();
        rows.stream().map(ExecutiveRow::employerName).filter(name -> name != null).forEach(byEmployer::add);
        return byEmployer.top(limit);
    }

    private List<BreakdownDto> companiesBySector(List<TriageCompanyResponse> universe) {
        Tally<String> bySector = new Tally<>();
        universe.forEach(company -> bySector.add(company.industry() == null ? OTHER : company.industry()));
        List<String> named = bySector.top(caps.maxSectors()).stream()
                .filter(sector -> !OTHER.equals(sector))
                .toList();
        List<BreakdownDto> breakdown = named.stream()
                .map(sector -> new BreakdownDto(sector, bySector.of(sector)))
                .collect(Collectors.toCollection(ArrayList::new));
        int other = bySector.outside(named);
        if (other > 0) {
            breakdown.add(new BreakdownDto(OTHER, other));
        }
        return breakdown;
    }

    private record PlacedExecutive(ExecutiveRow row, String sector, Seniority level) {}

    private record Hubs(List<TalentHubDto> leading, int elsewhere, int unlocated) {}

}
