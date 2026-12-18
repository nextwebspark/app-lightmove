package app.lightmove.api.core.wording;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.wording.service.WordingPlaceholders;
import app.lightmove.api.common.language.constant.Language;
import java.util.HashMap;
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
    @DisplayName("a plain text fills as it always has: quotes kept, a null left as written, a number ungrouped")
    void plainTextsFillAsBefore() {
        Map<String, String> withNull = new HashMap<>();
        withNull.put("name", null);
        assertThat(WordingPlaceholders.fill("'{name}' archived.", Map.of("name", "Mira"))).isEqualTo("'Mira' archived.");
        assertThat(WordingPlaceholders.fill("{name} archived.", withNull)).isEqualTo("{name} archived.");
        assertThat(WordingPlaceholders.fill("{ name } archived.", Map.of("name", "Mira"))).isEqualTo("{ name } archived.");
        assertThat(WordingPlaceholders.fill(
                "{count} executives.", Language.DE, Map.of("count", 12345))).isEqualTo("12345 executives.");
        assertThat(WordingPlaceholders.of("'{name}' archived.")).containsExactly("name");
    }

    @Test
    @DisplayName("a plural or a select reads as a message, and counts as a stray brace in an edit")
    void messages() {
        String plural = "{count, plural, one {# executive} other {# executives}} for {name}.";
        assertThat(WordingPlaceholders.of(plural)).containsExactly("count", "name");
        assertThat(WordingPlaceholders.fill(plural, Language.EN, Map.of("count", 2, "name", "Mira")))
                .isEqualTo("2 executives for Mira.");
        assertThat(WordingPlaceholders.hasStrayBrace(plural)).isTrue();
        assertThat(WordingPlaceholders.hasStrayBrace("{name} archived } there.")).isTrue();
    }

    @Test
    @DisplayName("filling leaves a placeholder with no value as written, and quotes a value with a dollar sign")
    void filling() {
        assertThat(WordingPlaceholders.fill("{name} owes {amount}.", Map.of("name", "Mira", "amount", "$5")))
                .isEqualTo("Mira owes $5.");
        assertThat(WordingPlaceholders.fill("{name} archived.", Map.of())).isEqualTo("{name} archived.");
    }
}
