package app.lightmove.api.core.email.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.lightmove.api.core.wording.service.Wording;
import app.lightmove.api.core.wording.service.WordingCatalogue;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ServedEmailWordsTest {

    @Test
    @DisplayName("an email text the catalogue lacks stops the boot, naming it, rather than failing a send")
    void anUncataloguedTextStopsTheBoot() {
        WordingCatalogue catalogue = mock(WordingCatalogue.class);
        when(catalogue.missing(anyCollection())).thenReturn(List.of("emails.verification.body"));

        assertThatThrownBy(() -> new ServedEmailWords(mock(Wording.class), catalogue).afterSingletonsInstantiated())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("emails.verification.body");
    }

    @Test
    @DisplayName("with every text catalogued the boot carries on")
    void aCompleteCatalogueBoots() {
        WordingCatalogue catalogue = mock(WordingCatalogue.class);
        when(catalogue.missing(anyCollection())).thenReturn(List.of());

        assertThatCode(() -> new ServedEmailWords(mock(Wording.class), catalogue).afterSingletonsInstantiated())
                .doesNotThrowAnyException();
    }
}
