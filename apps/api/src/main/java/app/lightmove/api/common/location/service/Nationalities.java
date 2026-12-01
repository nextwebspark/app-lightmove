package app.lightmove.api.common.location.service;

import app.lightmove.api.common.service.ClasspathJsonLoader;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * A nationality is citizenship, stored as its country's ISO 3166-1 alpha-2 code (#1468, V264). This reads one off a
 * code, a country's name or a demonym ("Egyptian"); V264 froze the same table into SQL for the rows already held.
 */
public final class Nationalities {

    private static final String RESOURCE = "data/nationality-demonyms.json";
    private static final Pattern CODE = Pattern.compile("^[A-Z]{2}$");
    private static final Map<String, String> CODE_BY_DEMONYM = demonyms();

    private Nationalities() {
    }

    /** Whether {@code code} is a country's ISO code exactly as it is stored: two capital letters. */
    public static boolean isCountryCode(String code) {
        return code != null && CODE.matcher(code).matches() && Countries.nameOfCode(code).isPresent();
    }

    /**
     * The ISO code a spelling names, or null. A bare code is read only in capitals — "no" or "in" in a nationality
     * cell is a word, not Norway or India.
     */
    public static String codeOf(String spelling) {
        if (spelling == null || spelling.isBlank()) {
            return null;
        }
        String trimmed = spelling.trim();
        if (isCountryCode(trimmed)) {
            return trimmed;
        }
        String demonym = CODE_BY_DEMONYM.get(Countries.normalise(trimmed));
        if (demonym != null) {
            return demonym;
        }
        return Countries.resolveSpelling(trimmed).map(country -> country.code()).orElse(null);
    }

    /** The country's English name for a stored code, or null for none. */
    public static String nameOf(String code) {
        return Countries.nameOfCode(code).orElse(null);
    }

    private static Map<String, String> demonyms() {
        Map<String, List<String>> file = ClasspathJsonLoader.load(new ObjectMapper(), RESOURCE,
                new TypeReference<LinkedHashMap<String, List<String>>>() {});
        Map<String, String> byDemonym = new HashMap<>();
        file.forEach((code, spellings) -> {
            if (Countries.nameOfCode(code).isEmpty()) {
                throw new IllegalStateException("%s names '%s', which is not an ISO country".formatted(RESOURCE, code));
            }
            spellings.forEach(spelling -> {
                String previous = byDemonym.put(Countries.normalise(spelling), code);
                if (previous != null && !previous.equals(code)) {
                    throw new IllegalStateException("%s gives '%s' to both %s and %s"
                            .formatted(RESOURCE, spelling, previous, code));
                }
            });
        });
        return Map.copyOf(byDemonym);
    }
}
