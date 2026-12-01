package app.lightmove.api.core.logging;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.logging.service.PersonalDataLogMasker;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Cloud Run's request log keeps every URL's path for 30 days, and a privacy link carries its raw token there (#1505).
 * Every path variable of the API and the SPA is decided here, and every route carrying a token must be dropped by an
 * exclusion in {@code ops/gcp/bootstrap.sh}; the query string is {@link RequestLogExclusionCoverageTest}'s.
 */
class PathTokenExclusionCoverageTest {

    private static final String ORIGIN = "https://app.uncava.com";
    private static final String SAMPLE_TOKEN = "Qk3xSampleToken9aZ";

    private static final Set<String> SECRET_IN_PATH = Set.of("token");

    /** Picked from a fixed list, a number, or public by design: a booking page's slug is sent to be shared. */
    private static final Set<String> SAFE_IN_PATH = Set.of("code", "key", "kind", "partNumber", "provider", "slug",
            "stage", "trigger", "version");

    /**
     * The profile photo's link is stored raw on purpose: every colleague's screen draws it, and it opens that one
     * picture. Its log entry holds nothing the database does not.
     */
    private static final Set<String> RAW_BY_DESIGN = Set.of("/api/v1/avatars/{token}");

    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{([A-Za-z]+)(?::[^}]*)?}");
    private static final Pattern SPA_ROUTE = Pattern.compile("\\bpath=\"([^\"]*)\"");
    private static final Pattern SPA_PARAMETER = Pattern.compile(":([A-Za-z]+)\\??");
    private static final Pattern PATH_TOKENS_FILTER =
            Pattern.compile("PATH_TOKENS_FILTER='[^']*httpRequest\\.requestUrl=~\"([^\"]+)\"'");
    private static final Pattern EMAIL_IMAGES_FILTER =
            Pattern.compile("EMAIL_IMAGES_FILTER='httpRequest\\.requestUrl:\"([^\"]+)\"'");

    private static List<String> apiRoutes;
    private static List<String> spaRoutes;
    private static Predicate<String> excluded;
    private static Pattern pathTokens;

    @BeforeAll
    static void readRoutesAndFilters() throws ClassNotFoundException, IOException {
        apiRoutes = apiRoutes();
        spaRoutes = spaRoutes();
        String bootstrap = Files.readString(repositoryRoot().resolve(Path.of("ops", "gcp", "bootstrap.sh")));
        pathTokens = Pattern.compile(groupOf(PATH_TOKENS_FILTER, bootstrap, "the path-tokens filter"));
        String emailImages = groupOf(EMAIL_IMAGES_FILTER, bootstrap, "the email-images filter");
        excluded = url -> pathTokens.matcher(url).find() || url.contains(emailImages);
    }

    @Test
    @DisplayName("the scan finds the privacy page's routes, so an empty scan cannot pass")
    void scanSeesThePrivacyRoutes() {
        assertThat(apiRoutes).contains("/api/v1/privacy/links/{token}", "/api/v1/privacy/links/{token}/opt-out");
        assertThat(spaRoutes).contains("/privacy/:token");
    }

    @Test
    @DisplayName("every path variable of the API and the SPA is a token, an id or known safe to log")
    void everyPathVariableIsDecided() {
        Set<String> undecided = new TreeSet<>();
        apiRoutes.forEach(route -> undecided.addAll(variablesOf(route, PATH_VARIABLE)));
        spaRoutes.forEach(route -> undecided.addAll(variablesOf(route, SPA_PARAMETER)));
        undecided.removeIf(name -> name.endsWith("Id") || SECRET_IN_PATH.contains(name) || SAFE_IN_PATH.contains(name));

        assertThat(undecided)
                .as("add each to SECRET_IN_PATH and bootstrap.sh's path-tokens exclusion, or to SAFE_IN_PATH")
                .isEmpty();
    }

    @Test
    @DisplayName("every API route with a token in its path is excluded from the request log and masked in ours")
    void everyApiTokenRouteIsExcludedAndMasked() {
        List<String> tokenRoutes = apiRoutes.stream()
                .filter(route -> carriesSecret(route, PATH_VARIABLE))
                .filter(route -> !RAW_BY_DESIGN.contains(route))
                .toList();

        assertThat(tokenRoutes).allSatisfy(route -> {
            String url = ORIGIN + sampleOf(route, PATH_VARIABLE);
            assertThat(excluded.test(url)).as("bootstrap.sh excludes %s", route).isTrue();
            assertThat(PersonalDataLogMasker.redact("GET " + url + " → 404"))
                    .as("PersonalDataLogMasker masks %s", route).doesNotContain(SAMPLE_TOKEN);
        });
    }

    @Test
    @DisplayName("every SPA route with a token in its path is absolute, excluded from the request log and masked in ours")
    void everySpaTokenRouteIsExcludedAndMasked() {
        List<String> tokenRoutes = spaRoutes.stream().filter(route -> carriesSecret(route, SPA_PARAMETER)).toList();

        assertThat(tokenRoutes).allSatisfy(route -> {
            assertThat(route).as("a token route nested under another is not checked: give it an absolute path")
                    .startsWith("/");
            String url = ORIGIN + sampleOf(route, SPA_PARAMETER);
            assertThat(excluded.test(url)).as("bootstrap.sh excludes %s", route).isTrue();
            assertThat(PersonalDataLogMasker.redact("Resend refused a notice linking " + url))
                    .as("PersonalDataLogMasker masks %s", route).doesNotContain(SAMPLE_TOKEN);
        });
    }

    @Test
    @DisplayName("the path-tokens filter keeps every route that carries no token")
    void thePathTokensFilterKeepsEveryOtherRoute() {
        Stream<String> apiUrls = apiRoutes.stream()
                .filter(route -> !carriesSecret(route, PATH_VARIABLE))
                .map(route -> ORIGIN + sampleOf(route, PATH_VARIABLE));
        Stream<String> spaUrls = spaRoutes.stream()
                .filter(route -> route.startsWith("/") && !carriesSecret(route, SPA_PARAMETER))
                .map(route -> ORIGIN + sampleOf(route, SPA_PARAMETER));

        assertThat(Stream.concat(apiUrls, spaUrls).filter(url -> pathTokens.matcher(url).find()).toList()).isEmpty();
    }

    private static List<String> apiRoutes() throws ClassNotFoundException {
        List<String> routes = new ArrayList<>();
        for (Class<?> controller : ControllerClasses.all()) {
            List<String> prefixes = pathsOf(AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class));
            for (RequestMapping mapping : ControllerClasses.handlersOf(controller).values()) {
                for (String prefix : prefixes) {
                    pathsOf(mapping).forEach(path -> routes.add(prefix + path));
                }
            }
        }
        return routes;
    }

    private static List<String> pathsOf(RequestMapping mapping) {
        return mapping == null || mapping.path().length == 0 ? List.of("") : List.of(mapping.path());
    }

    private static List<String> spaRoutes() throws IOException {
        Path source = repositoryRoot().resolve(Path.of("apps", "web", "src"));
        List<String> routes = new ArrayList<>();
        try (Stream<Path> files = Files.walk(source)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".tsx"))
                    .filter(path -> !path.getFileName().toString().contains(".test.")).toList()) {
                Matcher route = SPA_ROUTE.matcher(Files.readString(file));
                while (route.find()) {
                    routes.add(route.group(1));
                }
            }
        }
        return routes;
    }

    private static Set<String> variablesOf(String route, Pattern variable) {
        Set<String> names = new TreeSet<>();
        Matcher matcher = variable.matcher(route);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    private static boolean carriesSecret(String route, Pattern variable) {
        return variablesOf(route, variable).stream().anyMatch(SECRET_IN_PATH::contains);
    }

    private static String sampleOf(String route, Pattern variable) {
        return variable.matcher(route.replace("**", "rest"))
                .replaceAll(found -> SECRET_IN_PATH.contains(found.group(1)) ? SAMPLE_TOKEN : "sample");
    }

    private static String groupOf(Pattern pattern, String text, String what) {
        Matcher matcher = pattern.matcher(text);
        assertThat(matcher.find()).as("%s in ops/gcp/bootstrap.sh", what).isTrue();
        return matcher.group(1);
    }

    private static Path repositoryRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.isDirectory(dir.resolve(Path.of("apps", "api")))) {
                return dir;
            }
        }
        throw new IllegalStateException("No apps/api above " + Path.of("").toAbsolutePath());
    }
}
