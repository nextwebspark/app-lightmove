package app.lightmove.api.core.wording;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.lightmove.api.common.language.constant.Language;
import app.lightmove.api.core.wording.model.LiveWording;
import app.lightmove.api.core.wording.model.WordingEntry;
import app.lightmove.api.core.wording.model.WordingTranslation;
import app.lightmove.api.core.wording.service.Wording;
import app.lightmove.api.core.wording.service.WordingCatalogue;
import app.lightmove.api.core.wording.service.WordingStore;
import app.lightmove.api.core.wording.service.WordingTranslations;
import java.time.Clock;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

class WordingTranslationTest {

    private static final String SUBJECT = "emails.invitation.subject";

    private final WordingCatalogue catalogue = new WordingCatalogue(JsonMapper.builder().build());

    @Test
    @DisplayName("a reader gets the translation in their language, filled by its rules")
    void translated() {
        Wording wording = wordingWith(Map.of(SUBJECT,
                new WordingTranslation("{inviterName} hat Sie zu {workspaceName} auf Uncava eingeladen", fromOf(SUBJECT))));

        assertThat(wording.text(SUBJECT, Language.DE, Map.of("inviterName", "Mira", "workspaceName", "Meridian")))
                .isEqualTo("Mira hat Sie zu Meridian auf Uncava eingeladen");
        assertThat(wording.text(SUBJECT, Language.EN, Map.of("inviterName", "Mira", "workspaceName", "Meridian")))
                .isEqualTo("Mira invited you to Meridian on Uncava");
    }

    @Test
    @DisplayName("with no translation, or one in a language not yet written, the English serves")
    void missing() {
        Wording wording = wordingWith(Map.of());

        assertThat(wording.text(SUBJECT, Language.FR)).isEqualTo(catalogue.entry(SUBJECT).orElseThrow().shippedText());
    }

    @Test
    @DisplayName("a translation naming an argument the English lacks never serves, but the workspace's mode may be chosen by")
    void arguments() {
        Wording unknownArgument = wordingWith(Map.of(SUBJECT,
                new WordingTranslation("{firstName} hat Sie zu {workspaceName} eingeladen", fromOf(SUBJECT))));
        assertThat(unknownArgument.text(SUBJECT, Language.DE)).startsWith("{inviterName} invited you");

        Wording byMode = wordingWith(Map.of(SUBJECT, new WordingTranslation(
                "{inviterName} lädt Sie zu {mode, select, agency {Ihrer Kanzlei} other {{workspaceName}}} ein",
                fromOf(SUBJECT))));
        assertThat(byMode.text(SUBJECT, Language.DE,
                Map.of("inviterName", "Mira", "workspaceName", "Meridian", "mode", "agency")))
                .isEqualTo("Mira lädt Sie zu Ihrer Kanzlei ein");
    }

    @Test
    @DisplayName("a translation its values do not fit, a plural given no number, gives way to the English")
    void unfitValues() {
        Wording wording = wordingWith(Map.of(SUBJECT, new WordingTranslation(
                "{inviterName, plural, one {Eine Person} other {# Personen}} lädt Sie zu {workspaceName} ein",
                fromOf(SUBJECT))));

        assertThat(wording.text(SUBJECT, Language.DE, Map.of("inviterName", "Mira", "workspaceName", "Meridian")))
                .isEqualTo("Mira invited you to Meridian on Uncava");
    }

    @Test
    @DisplayName("a translation whose straight apostrophe would quote a placeholder away never serves")
    void quotingApostrophe() {
        Wording elided = wordingWith(Map.of(SUBJECT, new WordingTranslation(
                "{mode, select, agency {{inviterName} invite à l'{workspaceName}} other {{inviterName} vous invite}}",
                fromOf(SUBJECT))));
        Wording typographic = wordingWith(Map.of(SUBJECT, new WordingTranslation(
                "{mode, select, agency {{inviterName} invite à l’{workspaceName}} other {{inviterName} vous invite}}",
                fromOf(SUBJECT))));

        assertThat(elided.text(SUBJECT, Language.DE)).startsWith("{inviterName} invited you");
        assertThat(typographic.text(SUBJECT, Language.DE,
                Map.of("inviterName", "Mira", "workspaceName", "Atelier", "mode", "agency")))
                .isEqualTo("Mira invite à l’Atelier");
    }

    @Test
    @DisplayName("a text that ships with literal braces keeps them in its translation")
    void literalBraces() {
        String tagsBroken = "errors.REPORT_TEMPLATE_TAGS_BROKEN";
        Wording wording = wordingWith(Map.of(tagsBroken, new WordingTranslation(
                "Die Tags der Vorlage passen nicht zusammen. Prüfen Sie, ob jedes {{#…}} sein {{/…}} hat.",
                fromOf(tagsBroken))));

        assertThat(wording.text(tagsBroken, Language.DE)).startsWith("Die Tags der Vorlage");
    }

    @Test
    @DisplayName("a translation of older English still serves while its arguments match")
    void outdated() {
        Wording wording = wordingWith(Map.of(SUBJECT,
                new WordingTranslation("{inviterName} hat Sie zu {workspaceName} eingeladen", "000000000000")));

        assertThat(wording.text(SUBJECT, Language.DE)).isEqualTo("{inviterName} hat Sie zu {workspaceName} eingeladen");
    }

    private Wording wordingWith(Map<String, WordingTranslation> german) {
        WordingStore store = mock(WordingStore.class);
        when(store.live()).thenReturn(LiveWording.SHIPPED);
        return new Wording(catalogue, WordingTranslations.of(Map.of(Language.DE, german)), store,
                mock(PlatformTransactionManager.class), Clock.systemUTC());
    }

    private String fromOf(String key) {
        WordingEntry entry = catalogue.entry(key).orElseThrow();
        return entry.shippedSha256().substring(0, WordingTranslation.FROM_LENGTH);
    }
}
