package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.lightmove.api.core.wording.service.Wording;
import app.lightmove.api.core.wording.service.WordingCatalogue;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ServedReportLabelsTest {

    @Test
    @DisplayName("a report label the catalogue lacks stops the boot, naming it, rather than failing a report")
    void anUncataloguedLabelStopsTheBoot() {
        WordingCatalogue catalogue = mock(WordingCatalogue.class);
        when(catalogue.missing(anyCollection())).thenReturn(List.of("reports.cover.title"));

        assertThatThrownBy(() -> new ServedReportLabels(mock(Wording.class), catalogue).afterSingletonsInstantiated())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("reports.cover.title");
    }
}
