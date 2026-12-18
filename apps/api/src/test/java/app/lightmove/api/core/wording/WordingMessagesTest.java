package app.lightmove.api.core.wording;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.common.language.constant.Language;
import app.lightmove.api.core.wording.service.WordingMessages;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WordingMessagesTest {

    private static final String SHORTLISTED =
            "{count, plural, one {# executive is} other {# executives are}} on {name}'s shortlist.";

    @Test
    @DisplayName("a plural chooses its words by each language's rules")
    void plurals() {
        assertThat(WordingMessages.format(SHORTLISTED, Language.EN, Map.of("count", 1, "name", "Mira")))
                .isEqualTo("1 executive is on Mira's shortlist.");
        assertThat(WordingMessages.format(SHORTLISTED, Language.EN, Map.of("count", 3, "name", "Mira")))
                .isEqualTo("3 executives are on Mira's shortlist.");
        String polish = "{count, plural, one {# kandydat} few {# kandydaci} many {# kandydatów} other {# kandydata}}";
        assertThat(WordingMessages.format(polish, Language.PL, Map.of("count", 3))).isEqualTo("3 kandydaci");
        assertThat(WordingMessages.format(polish, Language.PL, Map.of("count", 5))).isEqualTo("5 kandydatów");
        assertThat(WordingMessages.format(polish, Language.PL, Map.of("count", 22))).isEqualTo("22 kandydaci");
    }

    @Test
    @DisplayName("a translation may choose a noun by the workspace's mode")
    void workspaceMode() {
        String german = "Fragen Sie {mode, select, agency {den Mandanten} other {den Geschäftsbereich}}.";
        assertThat(WordingMessages.format(german, Language.DE, Map.of("mode", "agency")))
                .isEqualTo("Fragen Sie den Mandanten.");
        assertThat(WordingMessages.format(german, Language.DE, Map.of("mode", "company")))
                .isEqualTo("Fragen Sie den Geschäftsbereich.");
    }

    @Test
    @DisplayName("arguments are every name a message fills, those inside its choices included")
    void arguments() {
        assertThat(WordingMessages.argumentsOf(SHORTLISTED)).containsExactly("count", "name");
        assertThat(WordingMessages.argumentsOf(
                "{mode, select, agency {Ask {contact}} other {Ask {unit}}}")).containsExactly("contact", "mode", "unit");
        assertThat(WordingMessages.argumentsOf("No braces, didn't need any.")).isEmpty();
    }

    @Test
    @DisplayName("an apostrophe stays as written, and a missing value shows as its name")
    void apostrophesAndMissingValues() {
        assertThat(WordingMessages.format("{name}'s mandate didn't move.", Language.EN, Map.of("name", "Mira")))
                .isEqualTo("Mira's mandate didn't move.");
        assertThat(WordingMessages.format("{name} archived.", Language.EN, Map.of())).isEqualTo("{name} archived.");
        Map<String, Object> withNull = new HashMap<>();
        withNull.put("name", null);
        assertThat(WordingMessages.format("{name} archived.", Language.EN, withNull)).isEqualTo("{name} archived.");
    }

    @Test
    @DisplayName("numbered arguments, other formats and broken braces are not messages we serve")
    void refused() {
        assertThat(WordingMessages.parses("{0} archived.")).isFalse();
        assertThat(WordingMessages.parses("Due {when, date, short}.")).isFalse();
        assertThat(WordingMessages.parses("{name} archived {.")).isFalse();
        assertThat(WordingMessages.parses("Check each {{#…}} has its {{/…}}.")).isFalse();
        assertThat(WordingMessages.parses("Check each '{{'#…'}}' has its '{{'/…'}}'.")).isTrue();
    }
}
