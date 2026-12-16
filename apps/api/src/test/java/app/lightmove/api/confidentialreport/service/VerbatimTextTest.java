package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What counts as the model copying a CV or a transcript word for word, and what is too little to rest on. */
class VerbatimTextTest {

    private static final VerbatimText CV = new VerbatimText("""
            Harbourline Holdings, Dubai
            Group Finance Director, 2019 – Present
            Co‑founded the group’s treasury desk and re­organised its
            cash pool across 14 operating​ companies.
            Net debt fell by −12% in 2021.
            """);

    @Test
    @DisplayName("a faithful copy counts whatever its case, its line breaks, its quotes or its dashes")
    void aFaithfulCopyCounts() {
        assertThat(CV.grounds("group finance director, 2019 - present")).isTrue();
        assertThat(CV.grounds("Co-founded the group's treasury desk")).isTrue();
        assertThat(CV.grounds("reorganised its cash pool across 14 operating companies")).isTrue();
        assertThat(CV.grounds("Net debt fell by -12% in 2021")).isTrue();
    }

    @Test
    @DisplayName("a reworded passage does not count")
    void aRewordedPassageDoesNot() {
        assertThat(CV.grounds("Group Finance Director since 2019")).isFalse();
        assertThat(CV.contains("Chief Executive Officer")).isFalse();
    }

    @Test
    @DisplayName("a passage too short to mean anything grounds nothing, though a short value is still found")
    void aShortPassageGroundsNothing() {
        assertThat(CV.grounds("2019")).isFalse();
        assertThat(CV.grounds("the group")).isFalse();
        assertThat(CV.grounds("  Dubai\n ")).isFalse();
        assertThat(CV.contains("Dubai")).isTrue();
        assertThat(CV.contains("2019")).isTrue();
        assertThat(CV.grounds("Group Finance")).isTrue();
    }

    @Test
    @DisplayName("nothing, or nothing but spaces, is never found")
    void blankIsNeverFound() {
        assertThat(CV.contains(null)).isFalse();
        assertThat(CV.contains("   ")).isFalse();
        assertThat(CV.grounds(null)).isFalse();
    }

    @Test
    @DisplayName("a non-breaking space and a soft hyphen fold away, so a copy that lost them still reads the same")
    void invisibleCharactersFoldAway() {
        assertThat(VerbatimText.normalised("Head of Planning")).isEqualTo("head of planning");
        assertThat(VerbatimText.normalised("re­organised﻿")).isEqualTo("reorganised");
        assertThat(VerbatimText.normalised("2015‐2019 — −")).isEqualTo("2015-2019 - -");
    }
}
