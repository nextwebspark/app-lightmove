package app.lightmove.api.core.email.constant;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** {@code wording/email.catalogue.json} is written from {@link EmailWording}, so the console lists what emails say. */
class EmailWordingCatalogueTest {

    private static final Path CATALOGUE = Path.of("src/main/resources/wording/email.catalogue.json");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    @DisplayName("the email catalogue matches EmailWording (UPDATE_WORDING_CATALOGUE=1 rewrites it)")
    void catalogueMatchesTheEmailWording() throws IOException {
        String written = catalogueOf(EmailWording.values());
        if (System.getenv("UPDATE_WORDING_CATALOGUE") != null) {
            Files.writeString(CATALOGUE, written);
        }
        assertThat(Files.readString(CATALOGUE)).isEqualTo(written);
    }

    @Test
    @DisplayName("every key is an email's, and no two texts share one")
    void keysAreEmailsAndUnique() {
        assertThat(Arrays.stream(EmailWording.values()).map(EmailWording::key))
                .allMatch(key -> key.startsWith("emails."))
                .doesNotHaveDuplicates();
    }

    private static String catalogueOf(EmailWording[] texts) {
        String entries = Arrays.stream(texts)
                .map(text -> """
                            {
                              "key": %s,
                              "page": %s,
                              "area": %s,
                              "kind": "email",%s
                              "text": %s
                            }""".formatted(quoted(text.key()), quoted(EmailWording.PAGE), quoted(text.area()),
                        text.maxLength() == null ? "" : "\n  \"maxLength\": " + text.maxLength() + ",",
                        quoted(text.shippedText())).indent(4).stripTrailing())
                .collect(Collectors.joining(",\n"));
        return "{\n  \"entries\": [\n" + entries + "\n  ],\n  \"neverOnScreen\": []\n}\n";
    }

    private static String quoted(String text) {
        return JSON.writeValueAsString(text);
    }
}
