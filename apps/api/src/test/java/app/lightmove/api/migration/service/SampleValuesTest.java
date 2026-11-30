package app.lightmove.api.migration.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** A field's sample shows enough to recognise it and never a whole address or phone number, wherever it sits. */
class SampleValuesTest {

    @Test
    @DisplayName("an address keeps its name and a phone its last four digits, wherever in the text they are")
    void addressesAndPhonesAreShortened() {
        assertThat(SampleValues.shortened(" khalid.alharbi@example.com ")).isEqualTo("khalid.alharbi@…");
        assertThat(SampleValues.shortened("Jane Doe <jane.doe@acme.com>")).isEqualTo("Jane Doe <jane.doe@…>");
        assertThat(SampleValues.shortened("jane@a.com; bob@b.com")).isEqualTo("jane@…; bob@…");
        assertThat(SampleValues.shortened("[{\"email\": \"jane@acme.com\"}]")).isEqualTo("[{\"email\": \"jane@…\"}]");
        assertThat(SampleValues.shortened("+966 50 771 3308")).isEqualTo("…3308");
        assertThat(SampleValues.shortened("Mobile: +44 7700 900123")).isEqualTo("Mobile: …0123");
        assertThat(SampleValues.shortened("07700 900123 / 07700 900456")).isEqualTo("…0123 / …0456");
    }

    @Test
    @DisplayName("a date, a short number and a long text stay recognisable")
    void otherValuesStayRecognisable() {
        assertThat(SampleValues.shortened("2019-03-04")).isEqualTo("2019-03-04");
        assertThat(SampleValues.shortened("1500000")).isEqualTo("1500000");
        assertThat(SampleValues.shortened("Energy")).isEqualTo("Energy");
        assertThat(SampleValues.shortened("x".repeat(80))).isEqualTo("x".repeat(60) + "…");
    }
}
