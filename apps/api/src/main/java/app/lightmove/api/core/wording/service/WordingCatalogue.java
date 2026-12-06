package app.lightmove.api.core.wording.service;

import app.lightmove.api.core.wording.constant.WordingKind;
import app.lightmove.api.core.wording.constant.WordingSurface;
import app.lightmove.api.core.wording.model.NeverOnScreenWord;
import app.lightmove.api.core.wording.model.WordingCatalogueFile;
import app.lightmove.api.core.wording.model.WordingCatalogueFileEntry;
import app.lightmove.api.core.wording.model.WordingEntry;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Every editable text as this release shipped it ({@code wording/*.catalogue.json}); a duplicated key fails boot. */
@Component
public class WordingCatalogue {

    static final String LOCATION = "classpath*:wording/*.catalogue.json";

    /** The draft table's key column. */
    private static final int MAX_KEY_LENGTH = 160;

    private final Map<String, WordingEntry> entries;
    private final Map<String, Pattern> neverOnScreen;

    public WordingCatalogue(ObjectMapper json) {
        Map<String, WordingEntry> read = new LinkedHashMap<>();
        Map<String, Pattern> words = new LinkedHashMap<>();
        for (Resource resource : resources()) {
            WordingCatalogueFile file = parse(json, resource);
            file.entries().forEach(fileEntry -> {
                WordingEntry entry = entryOf(fileEntry);
                if (read.putIfAbsent(entry.key(), entry) != null) {
                    throw new IllegalStateException("Wording key " + entry.key() + " is catalogued twice");
                }
            });
            if (file.neverOnScreen() != null) {
                file.neverOnScreen().forEach(word -> words.put(word.word(), patternOf(word)));
            }
        }
        this.entries = Collections.unmodifiableMap(read);
        this.neverOnScreen = Collections.unmodifiableMap(words);
    }

    public Optional<WordingEntry> entry(String key) {
        return Optional.ofNullable(entries.get(key));
    }

    public Collection<WordingEntry> entries() {
        return entries.values();
    }

    /** The first never-on-screen word the text holds, spelled as the list spells it rather than as the text does. */
    /** The keys the catalogue does not hold. */
    public List<String> missing(Collection<String> keys) {
        return keys.stream().filter(key -> !entries.containsKey(key)).toList();
    }

    /** Every never-on-screen word the text holds, in the list's order. */
    public List<String> neverOnScreenWordsIn(String text) {
        return neverOnScreen.entrySet().stream()
                .filter(word -> word.getValue().matcher(text).find())
                .map(Map.Entry::getKey)
                .toList();
    }

    public static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static Resource[] resources() {
        try {
            return new PathMatchingResourcePatternResolver().getResources(LOCATION);
        } catch (IOException unreadable) {
            throw new IllegalStateException("Could not list " + LOCATION, unreadable);
        }
    }

    private static WordingCatalogueFile parse(ObjectMapper json, Resource resource) {
        try (InputStream in = resource.getInputStream()) {
            return json.readValue(in, WordingCatalogueFile.class);
        } catch (IOException | JacksonException unreadable) {
            throw new IllegalStateException("Could not read " + resource.getDescription(), unreadable);
        }
    }

    private static WordingEntry entryOf(WordingCatalogueFileEntry file) {
        if (file.key() == null || file.key().isBlank() || file.text() == null || file.text().isBlank()) {
            throw new IllegalStateException("A wording entry needs a key and a text: " + file.key());
        }
        if (file.key().length() > MAX_KEY_LENGTH) {
            throw new IllegalStateException("Wording key " + file.key() + " is longer than " + MAX_KEY_LENGTH);
        }
        WordingKind kind = WordingKind.ofValue(file.kind());
        WordingSurface surface = file.surface() == null ? surfaceOf(kind) : WordingSurface.valueOf(file.surface());
        // An email's or a report's text on the screens' surface would be served on the public bundle.
        if (surface == WordingSurface.SCREENS && surfaceOf(kind) != WordingSurface.SCREENS) {
            throw new IllegalStateException("Wording " + file.key() + " is a " + kind.getValue() + " on the screens");
        }
        int maxLength = Math.max(file.maxLength() != null ? file.maxLength() : kind.getDefaultMaxLength(),
                file.text().length());
        return new WordingEntry(file.key(), file.page(), file.area(), kind, surface, file.text(),
                WordingPlaceholders.of(file.text()), maxLength, sha256(file.text()));
    }

    private static WordingSurface surfaceOf(WordingKind kind) {
        return switch (kind) {
            case EMAIL -> WordingSurface.EMAILS;
            case REPORT -> WordingSurface.REPORTS;
            default -> WordingSurface.SCREENS;
        };
    }

    private static Pattern patternOf(NeverOnScreenWord word) {
        String bounded = "\\b" + Pattern.quote(word.word()) + "\\b";
        return word.caseSensitive() ? Pattern.compile(bounded)
                : Pattern.compile(bounded, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
