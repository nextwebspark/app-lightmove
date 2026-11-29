package app.lightmove.api.enrichment.candidate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.lightmove.api.candidate.constant.EvidenceSourceKind;
import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.candidate.constant.NoteOutcome;
import app.lightmove.api.candidate.constant.PersonNoteKind;
import app.lightmove.api.candidate.model.CandidateMaterial;
import app.lightmove.api.candidate.model.DocumentOnFile;
import app.lightmove.api.candidate.model.EvidenceSource;
import app.lightmove.api.candidate.model.NoteOnFile;
import app.lightmove.api.candidate.model.SpokenLine;
import app.lightmove.api.candidate.model.TranscriptOnFile;
import app.lightmove.api.candidate.model.StoredDocumentFile;
import app.lightmove.api.candidate.service.CandidateMaterialService;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import app.lightmove.api.position.service.PositionDocumentTextReader;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CandidateMaterialReaderTest {

    private static final UUID PROJECT = UUID.randomUUID();
    private static final UUID CANDIDATE = UUID.randomUUID();

    private final CandidateMaterialService material = mock(CandidateMaterialService.class);
    private final PositionDocumentTextReader textReader = mock(PositionDocumentTextReader.class);
    private final CandidateMaterialReader reader = new CandidateMaterialReader(material, textReader);

    @Test
    @DisplayName("two long documents share the budget: the second is cut, never dropped, and an image is left out")
    void longDocumentsShareTheBudget() {
        when(material.materialOf(PROJECT, CANDIDATE)).thenReturn(new CandidateMaterial(List.of(), List.of(
                document("CV", PersonDocumentCategory.CV, DocumentFormat.PDF),
                document("Photo", PersonDocumentCategory.OTHER, DocumentFormat.PNG),
                document("Reference", PersonDocumentCategory.REFERENCE, DocumentFormat.DOCX))));
        when(material.open(any())).thenAnswer(call -> new ByteArrayInputStream(new byte[] {1}));
        when(textReader.readUpTo(any(), anyInt()))
                .thenAnswer(call -> "x".repeat(Math.min(25_000, (int) call.getArgument(1))));

        MaterialText text = reader.read(PROJECT, CANDIDATE);

        assertThat(text.documentCount()).isEqualTo(2);
        assertThat(text.documents()).contains("=== D1 · CV: CV ===", "=== D2 · Reference: Reference ===")
                .doesNotContain("Photo");
        assertThat(text.sources()).containsOnlyKeys("D1", "D2");
        assertThat(text.sources().get("D2")).satisfies(source -> {
            assertThat(source.kind()).isEqualTo(EvidenceSourceKind.DOCUMENT);
            assertThat(source.label()).isEqualTo("Reference · Reference");
            assertThat(source.refId()).isNotNull();
        });
        assertThat(text.documents().length()).isLessThanOrEqualTo(CandidateMaterialReader.MAX_DOCUMENTS + 2);
    }

    @Test
    @DisplayName("a LinkedIn note reaches the model under the network's own spelling")
    void aLinkedInNoteIsLabelledLinkedIn() {
        when(material.materialOf(PROJECT, CANDIDATE)).thenReturn(new CandidateMaterial(List.of(note(
                PersonNoteKind.LINKEDIN, "Replied to the InMail.", null)), List.of()));

        assertThat(reader.read(PROJECT, CANDIDATE).notes()).startsWith("- N1 [LinkedIn · ");
    }

    @Test
    @DisplayName("a WhatsApp note reaches the model under the network's own spelling")
    void aWhatsAppNoteIsLabelledWhatsApp() {
        when(material.materialOf(PROJECT, CANDIDATE)).thenReturn(new CandidateMaterial(List.of(note(
                PersonNoteKind.WHATSAPP, "Sent the role outline.", null)), List.of()));

        assertThat(reader.read(PROJECT, CANDIDATE).notes()).startsWith("- N1 [WhatsApp · ");
    }

    @Test
    @DisplayName("a call logged by its outcome alone reaches the model as how it went")
    void anOutcomeOnlyCallSaysHowItWent() {
        when(material.materialOf(PROJECT, CANDIDATE)).thenReturn(new CandidateMaterial(List.of(note(
                PersonNoteKind.CALL, "", NoteOutcome.NO_ANSWER)), List.of()));

        assertThat(reader.read(PROJECT, CANDIDATE).notes()).startsWith("- N1 [Call · ").endsWith(" · No answer]");
    }

    @Test
    @DisplayName("each note is cited by its id, and what the id names — its author among it — never reaches the model")
    void aNoteIsCitedByIdAndNamedOnlyToTheConsultant() {
        UUID noteId = UUID.randomUUID();
        Instant written = Instant.parse("2026-09-16T09:00:00Z");
        when(material.materialOf(PROJECT, CANDIDATE)).thenReturn(new CandidateMaterial(List.of(
                new NoteOnFile(noteId, PersonNoteKind.GENERAL, written, null, "Calm with the board.", null,
                        "Yara Haddad"),
                new NoteOnFile(UUID.randomUUID(), PersonNoteKind.CALL, written, null, "Spoke briefly.", null, null)),
                List.of()));

        MaterialText text = reader.read(PROJECT, CANDIDATE);

        assertThat(text.notes()).contains("- N1 [General · 16 Sep 2026] Calm with the board.",
                "- N2 [Call · 16 Sep 2026] Spoke briefly.").doesNotContain("Yara Haddad");
        assertThat(text.sources().get("N1"))
                .isEqualTo(new EvidenceSource(EvidenceSourceKind.NOTE, noteId, "Note · Yara Haddad", written));
        assertThat(text.sources().get("N2").label()).isEqualTo("Note");
        assertThat(text.speaksToBehaviour()).isTrue();
        assertThat(text.citable()).containsOnlyKeys("P", "N1", "N2");
    }

    @Test
    @DisplayName("notes past the budget are named as left out, and only the notes sent are counted")
    void notesOverTheBudgetAreLeftOutAndNotCounted() {
        List<NoteOnFile> notes = IntStream.range(0, 20)
                .mapToObj(day -> note(PersonNoteKind.CALL, "Call " + day + " " + "y".repeat(1_500), null))
                .toList();
        when(material.materialOf(PROJECT, CANDIDATE)).thenReturn(new CandidateMaterial(notes, List.of()));

        MaterialText text = reader.read(PROJECT, CANDIDATE);

        assertThat(text.notes()).endsWith(CandidateMaterialReader.OLDER_NOTES_LEFT_OUT);
        assertThat(text.noteCount()).isLessThan(20).isEqualTo(text.notes().split("\n").length - 1);
        assertThat(text.sources()).hasSize(text.noteCount());
        assertThat(text.documents()).isEqualTo(MaterialText.NONE_ON_FILE);
    }

    @Test
    @DisplayName("a call's transcript reaches the assessment as speaker turns, the team marked and contacts taken out")
    void transcriptIsWrittenAsTurnsWithContactsRedacted() {
        Instant start = Instant.parse("2026-10-12T14:00:00Z");
        when(material.materialOf(PROJECT, CANDIDATE)).thenReturn(CandidateMaterial.NONE);
        UUID meetingId = UUID.randomUUID();
        when(material.transcriptsOf(PROJECT, CANDIDATE)).thenReturn(List.of(new TranscriptOnFile(meetingId,
                "First conversation", start, List.of(
                        new SpokenLine(start.plusSeconds(5), "Yara Haddad", "Tell me about the IPO.", true),
                        new SpokenLine(start.plusSeconds(65), "Priya Raman", "I led the finance team through it.", false),
                        new SpokenLine(start.plusSeconds(70), "Priya Raman", "Write to priya@example.com.", false),
                        new SpokenLine(start.plusSeconds(3_725), "Yara Haddad", "Thanks.", true)))));

        MaterialText text = reader.readForAssessment(PROJECT, CANDIDATE);

        assertThat(text.transcriptCount()).isEqualTo(1);
        assertThat(text.sources()).containsExactly(Map.entry("T1",
                new EvidenceSource(EvidenceSourceKind.TRANSCRIPT, meetingId, "Call", start)));
        assertThat(text.withoutTranscripts().sources()).isEmpty();
        assertThat(text.transcripts()).startsWith("=== T1 · Call: First conversation · 12 Oct 2026 ===")
                .contains("[00:05] Yara Haddad (your team): Tell me about the IPO.",
                        "[01:05] Priya Raman: I led the finance team through it. Write to",
                        "[1:02:05] Yara Haddad (your team): Thanks.")
                .doesNotContain("priya@example.com");
    }

    @Test
    @DisplayName("a long call keeps its start and end, a call past the budget is left out, and Background reads none")
    void transcriptsShareTheBudget() {
        Instant start = Instant.parse("2026-10-12T14:00:00Z");
        // Words rather than one long run of letters: the contact patterns are slow on a single endless token.
        TranscriptOnFile longCall = new TranscriptOnFile(null, "Long call", start, List.of(
                new SpokenLine(start, "Priya Raman", "OPENING " + "said ".repeat(20_000), false),
                new SpokenLine(start.plusSeconds(60), "Yara Haddad", "asked ".repeat(16_000) + "CLOSING", true)));
        when(material.materialOf(PROJECT, CANDIDATE)).thenReturn(CandidateMaterial.NONE);
        when(material.transcriptsOf(PROJECT, CANDIDATE)).thenReturn(List.of(longCall, longCall, longCall));

        MaterialText text = reader.readForAssessment(PROJECT, CANDIDATE);

        assertThat(text.transcriptCount()).isEqualTo(2);
        assertThat(text.transcripts()).contains("OPENING", "CLOSING", "the middle of the call is left out")
                .endsWith(CandidateMaterialReader.EARLIER_CALLS_LEFT_OUT);
        assertThat(text.transcripts().length()).isLessThanOrEqualTo(CandidateMaterialReader.MAX_TRANSCRIPTS + 100);
        assertThat(text.sources()).containsOnlyKeys("T1", "T2");
        assertThat(text.transcripts().split("=== T\\d · Call: ")).allSatisfy(block ->
                assertThat(block.isEmpty() || block.length() >= CandidateMaterialReader.LEAST_TRANSCRIPT).isTrue());
        assertThat(reader.read(PROJECT, CANDIDATE).transcripts()).isEqualTo(MaterialText.NONE_ON_FILE);
    }

    @Test
    @DisplayName("a ninety-minute call reaches the assessment whole, its middle included")
    void aNinetyMinuteCallIsReadWhole() {
        Instant start = Instant.parse("2026-10-12T14:00:00Z");
        List<SpokenLine> lines = new ArrayList<>();
        for (int minute = 0; minute < 90; minute++) {
            String words = (minute == 45 ? "MIDDLE " : "") + "we talked about the role and the team ".repeat(24);
            lines.add(new SpokenLine(start.plusSeconds(minute * 60L), minute % 2 == 0 ? "Priya Raman" : "Yara Haddad",
                    words, minute % 2 == 1));
        }
        when(material.materialOf(PROJECT, CANDIDATE)).thenReturn(CandidateMaterial.NONE);
        when(material.transcriptsOf(PROJECT, CANDIDATE))
                .thenReturn(List.of(new TranscriptOnFile(null, "Ninety minutes", start, lines)));

        MaterialText text = reader.readForAssessment(PROJECT, CANDIDATE);

        assertThat(text.transcripts().length()).isGreaterThan(80_000);
        assertThat(text.transcripts()).contains("MIDDLE").doesNotContain("the middle of the call is left out");
    }

    private static DocumentOnFile document(String title, PersonDocumentCategory category, DocumentFormat format) {
        return new DocumentOnFile(UUID.randomUUID(), title, category, category == PersonDocumentCategory.CV,
                Instant.now(), new StoredDocumentFile(title, format.contentType(), 10, "key-" + title, false));
    }

    private static NoteOnFile note(PersonNoteKind kind, String body, NoteOutcome outcome) {
        return new NoteOnFile(UUID.randomUUID(), kind, Instant.parse("2026-10-01T09:00:00Z"), null, body, outcome,
                null);
    }
}
