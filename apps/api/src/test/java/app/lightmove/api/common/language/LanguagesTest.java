package app.lightmove.api.common.language;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.lightmove.api.common.language.constant.Language;
import app.lightmove.api.common.language.service.Languages;
import app.lightmove.api.core.error.model.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LanguagesTest {

    private final Languages everyLanguage = new Languages(true);
    private final Languages offeredOnly = new Languages(false);

    @Test
    @DisplayName("a language still being translated is shown only where the deployment asks for it")
    void hiddenLanguages() {
        assertThat(offeredOnly.shown()).containsExactly(Language.EN);
        assertThat(everyLanguage.shown()).containsExactly(Language.values());
        assertThat(offeredOnly.shownOf("de")).isEmpty();
        assertThat(everyLanguage.shownOf(" DE ")).contains(Language.DE);
    }

    @Test
    @DisplayName("a stored code that names no language, Arabic included, is not chosen")
    void unknownCodes() {
        assertThat(everyLanguage.shownOf("ar")).isEmpty();
        assertThat(everyLanguage.shownOf("")).isEmpty();
        assertThat(everyLanguage.shownOf(null)).isEmpty();
    }

    @Test
    @DisplayName("the browser's first shown language wins by its weights, and English answers anything else")
    void acceptLanguage() {
        assertThat(everyLanguage.fromAcceptLanguage("de-CH,de;q=0.9,en;q=0.8")).isEqualTo(Language.DE);
        assertThat(everyLanguage.fromAcceptLanguage("ja,fr;q=0.5,en;q=0.4")).isEqualTo(Language.FR);
        assertThat(everyLanguage.fromAcceptLanguage("en;q=0.2,fr;q=0.9")).isEqualTo(Language.FR);
        assertThat(everyLanguage.fromAcceptLanguage("de;q=0,fr;q=0")).isEqualTo(Language.EN);
        assertThat(offeredOnly.fromAcceptLanguage("de-DE,de")).isEqualTo(Language.EN);
        assertThat(everyLanguage.fromAcceptLanguage("*")).isEqualTo(Language.EN);
        assertThat(everyLanguage.fromAcceptLanguage("not a header;;;")).isEqualTo(Language.EN);
        assertThat(everyLanguage.fromAcceptLanguage(null)).isEqualTo(Language.EN);
    }

    @Test
    @DisplayName("a choice is a shown language or nothing; anything else is refused on its field")
    void choosing() {
        assertThat(everyLanguage.requireChoosable("fr", "language")).contains(Language.FR);
        assertThat(everyLanguage.requireChoosable(" ", "language")).isEmpty();
        assertThatThrownBy(() -> offeredOnly.requireChoosable("fr", "language")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> everyLanguage.requireChoosable("ar", "language")).isInstanceOf(ApiException.class);
    }
}
