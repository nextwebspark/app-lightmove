package app.lightmove.api.core.wording;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/**
 * A server catalogue file ({@code wording/*.catalogue.json}) written from the enum that ships its texts, and the
 * check that the file in the tree is that one; {@code UPDATE_WORDING_CATALOGUE=1} rewrites it.
 */
public final class WordingCatalogueFiles {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private WordingCatalogueFiles() {
    }

    public record Entry(String key, String page, String area, String kind, @Nullable Integer maxLength, String text) {
    }

    public static void assertWrittenFrom(Path catalogue, List<Entry> entries) {
        String written = catalogueOf(entries);
        try {
            if (System.getenv("UPDATE_WORDING_CATALOGUE") != null) {
                Files.writeString(catalogue, written);
            }
            assertThat(Files.readString(catalogue)).isEqualTo(written);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static String catalogueOf(List<Entry> entries) {
        String written = entries.stream()
                .map(entry -> """
                            {
                              "key": %s,
                              "page": %s,
                              "area": %s,
                              "kind": %s,%s
                              "text": %s
                            }""".formatted(quoted(entry.key()), quoted(entry.page()), quoted(entry.area()),
                        quoted(entry.kind()),
                        entry.maxLength() == null ? "" : "\n  \"maxLength\": " + entry.maxLength() + ",",
                        quoted(entry.text())).indent(4).stripTrailing())
                .collect(Collectors.joining(",\n"));
        return "{\n  \"entries\": [\n" + written + "\n  ],\n  \"neverOnScreen\": []\n}\n";
    }

    private static String quoted(String text) {
        return JSON.writeValueAsString(text);
    }
}
