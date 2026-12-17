package app.lightmove.api.core.wording;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.wording.service.WordingPlaceholders;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WordingPlaceholdersTest {

    @Test
    @DisplayName("placeholders are the names in braces, each once")
    void namesInBraces() {
        assertThat(WordingPlaceholders.of("{inviter} added you to {workspace}, {inviter}.")).containsExactly(
                "inviter", "workspace");
        assertThat(WordingPlaceholders.of("No braces here.")).isEmpty();
    }

    @Test
    @DisplayName("a brace that is not a placeholder is stray")
    void strayBraces() {
        assertThat(WordingPlaceholders.hasStrayBrace("{name} archived.")).isFalse();
        assertThat(WordingPlaceholders.hasStrayBrace("{name} archived {.")).isTrue();
        assertThat(WordingPlaceholders.hasStrayBrace("{first name} archived.")).isTrue();
    }

    @Test
    @DisplayName("filling leaves a placeholder with no value as written, and quotes a value with a dollar sign")
    void filling() {
        assertThat(WordingPlaceholders.fill("{name} owes {amount}.", Map.of("name", "Mira", "amount", "$5")))
                .isEqualTo("Mira owes $5.");
        assertThat(WordingPlaceholders.fill("{name} archived.", Map.of())).isEqualTo("{name} archived.");
    }
}
