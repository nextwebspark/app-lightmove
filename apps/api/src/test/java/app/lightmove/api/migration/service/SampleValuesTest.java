package app.lightmove.api.migration.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** A field's sample shows enough to recognise it and never a whole address or phone number. */
class SampleValuesTest {

    @Test
    @DisplayName("an address keeps its name, a phone its last four digits, a long text its first sixty characters")
    void samplesAreShortened() {
        assertThat(SampleValues.shortened(" khalid.alharbi@example.com ")).isEqualTo("khalid.alharbi@…");
        assertThat(SampleValues.shortened("+966 50 771 3308")).isEqualTo("…3308");
        assertThat(SampleValues.shortened("Energy")).isEqualTo("Energy");
        assertThat(SampleValues.shortened("x".repeat(80))).isEqualTo("x".repeat(60) + "…");
        assertThat(SampleValues.shortened("2019")).as("a short number is no phone").isEqualTo("2019");
    }
}
