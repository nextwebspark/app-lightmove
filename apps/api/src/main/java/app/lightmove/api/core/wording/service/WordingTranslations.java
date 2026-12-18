package app.lightmove.api.core.wording.service;

import app.lightmove.api.common.language.constant.Language;
import app.lightmove.api.core.wording.model.WordingTranslation;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * The translations shipped beside the English ({@code wording/<language>/*.json}, key → text and the English it came
 * from). Whether one may serve is {@link Wording}'s to decide; the tests hold the files complete and current.
 */
@Component
public class WordingTranslations {

    private static final TypeReference<Map<String, WordingTranslation>> FILE = new TypeReference<>() {
    };

    private final Map<Language, Map<String, WordingTranslation>> byLanguage;

    @Autowired
    public WordingTranslations(ObjectMapper json) {
        Map<Language, Map<String, WordingTranslation>> read = new EnumMap<>(Language.class);
        for (Language language : Language.values()) {
            if (language == Language.EN) {
                continue;
            }
            Map<String, WordingTranslation> texts = new HashMap<>();
            for (Resource resource : resources("classpath*:wording/" + language.code() + "/*.json")) {
                parse(json, resource).forEach((key, translation) -> {
                    if (texts.putIfAbsent(key, translation) != null) {
                        throw new IllegalStateException("Wording " + key + " is translated into " + language.code()
                                + " twice");
                    }
                });
            }
            read.put(language, Collections.unmodifiableMap(texts));
        }
        this.byLanguage = Collections.unmodifiableMap(read);
    }

    private WordingTranslations(Map<Language, Map<String, WordingTranslation>> byLanguage) {
        this.byLanguage = Map.copyOf(byLanguage);
    }

    /** Translations given outright, as a test builds them. */
    public static WordingTranslations of(Map<Language, Map<String, WordingTranslation>> byLanguage) {
        return new WordingTranslations(byLanguage);
    }

    public Optional<WordingTranslation> of(Language language, String key) {
        return Optional.ofNullable(byLanguage.getOrDefault(language, Map.of()).get(key));
    }

    public Map<String, WordingTranslation> all(Language language) {
        return byLanguage.getOrDefault(language, Map.of());
    }

    private static Resource[] resources(String location) {
        try {
            return new PathMatchingResourcePatternResolver().getResources(location);
        } catch (IOException unreadable) {
            throw new IllegalStateException("Could not list " + location, unreadable);
        }
    }

    private static Map<String, WordingTranslation> parse(ObjectMapper json, Resource resource) {
        try (InputStream in = resource.getInputStream()) {
            return json.readValue(in, FILE);
        } catch (IOException | JacksonException unreadable) {
            throw new IllegalStateException("Could not read " + resource.getDescription(), unreadable);
        }
    }
}
