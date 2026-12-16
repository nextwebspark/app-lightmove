package app.lightmove.api.candidate.model;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.EvidenceSourceKind;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EvidenceSourceNamesTest {

    private static final Instant AT = Instant.parse("2026-09-16T09:00:00Z");

    @Test
    @DisplayName("a source is named as its note's author and its document stand today, or by its kind once gone")
    void namesFollowTheRecordsAsTheyStand() {
        UUID note = UUID.randomUUID();
        UUID document = UUID.randomUUID();
        EvidenceSourceNames names = new EvidenceSourceNames(Map.of(note, "Yara Haddad"),
                Map.of(document, "CV · Layla Mansour CV"));

        assertThat(names.labelOf(new EvidenceSource(EvidenceSourceKind.NOTE, note, AT)))
                .isEqualTo("Note · Yara Haddad");
        assertThat(names.labelOf(new EvidenceSource(EvidenceSourceKind.NOTE, UUID.randomUUID(), AT)))
                .isEqualTo("Note");
        assertThat(names.labelOf(new EvidenceSource(EvidenceSourceKind.DOCUMENT, document, AT)))
                .isEqualTo("CV · Layla Mansour CV");
        assertThat(names.labelOf(new EvidenceSource(EvidenceSourceKind.DOCUMENT, UUID.randomUUID(), AT)))
                .isEqualTo("Document");
        assertThat(names.labelOf(new EvidenceSource(EvidenceSourceKind.TRANSCRIPT, null, AT))).isEqualTo("Call");
        assertThat(names.labelOf(new EvidenceSource(EvidenceSourceKind.PROFILE, null, null)))
                .isEqualTo("LinkedIn profile");
    }
}
