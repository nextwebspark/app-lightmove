package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.PersonNoteKind;
import app.lightmove.api.candidate.model.NoteOnFile;
import app.lightmove.api.candidate.model.SpokenLine;
import app.lightmove.api.candidate.model.TranscriptOnFile;
import app.lightmove.api.common.transcript.CallTranscriptText;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** How the calls and the notes are written out for the narrative's prompt: each held to its share, no contact left. */
class ReportSourceReaderTest {

    private static final Instant NEWEST_CALL = Instant.parse("2026-11-02T09:00:00Z");
    private static final Instant OLDER_CALL = Instant.parse("2026-10-20T09:00:00Z");

    @Test
    @DisplayName("one call longer than the whole budget keeps its start and its end, rather than every call going")
    void aLongCallKeepsItsStartAndEnd() {
        TranscriptOnFile hourAndAHalf = call(NEWEST_CALL, IntStream.range(0, 540).mapToObj(minute ->
                new SpokenLine(NEWEST_CALL.plus(Duration.ofSeconds(minute * 10L)), "Margot Ellery",
                        "Line " + minute + " about building a finance team the operating companies trust.", false))
                .toList());
        TranscriptOnFile older = call(OLDER_CALL, List.of(
                new SpokenLine(OLDER_CALL, "Margot Ellery", "An older call.", false)));

        String written = ReportSourceReader.transcriptsOf(List.of(hourAndAHalf, older));

        assertThat(written).hasSizeLessThanOrEqualTo(ReportSourceReader.MAX_TRANSCRIPT_CHARACTERS)
                .startsWith("Call of 2 Nov 2026\n00:00 Margot Ellery: Line 0 ")
                .contains(CallTranscriptText.MIDDLE_LEFT_OUT)
                .contains("1:29:50 Margot Ellery: Line 539 ")
                .doesNotContain("An older call.");
    }

    @Test
    @DisplayName("calls that fit are read newest first, each line its time into the call, a colleague marked")
    void callsThatFitAreReadWhole() {
        TranscriptOnFile newest = call(NEWEST_CALL, List.of(
                new SpokenLine(NEWEST_CALL.plusSeconds(252), "Yara Haddad", "Why now?", true),
                new SpokenLine(NEWEST_CALL.plusSeconds(580), "Margot Ellery", "Call me on +971 50 123 4567.", false)));
        TranscriptOnFile older = call(OLDER_CALL, List.of(
                new SpokenLine(OLDER_CALL.plusSeconds(10), "Margot Ellery", "An older call.", false)));

        assertThat(ReportSourceReader.transcriptsOf(List.of(newest, older))).isEqualTo("""
                Call of 2 Nov 2026
                04:12 Yara Haddad (your team): Why now?
                09:40 Margot Ellery: Call me on [phone removed].

                Call of 20 Oct 2026
                00:10 Margot Ellery: An older call.""");
    }

    @Test
    @DisplayName("what may be quoted is the words said and the notes' text, never the headings, speakers or dates")
    void onlyTheWordsSaidAndWrittenAreQuotable() {
        TranscriptOnFile newest = call(NEWEST_CALL, List.of(
                new SpokenLine(NEWEST_CALL.plusSeconds(252), "Yara Haddad", "Why now?", true),
                new SpokenLine(NEWEST_CALL.plusSeconds(580), "", "I want a seat where finance shapes it.", false)));

        assertThat(QuotableMaterial.spokenWordsOf(ReportSourceReader.transcriptsOf(List.of(newest))))
                .isEqualTo("Why now?\nI want a seat where finance shapes it.");
        assertThat(QuotableMaterial.noteTextOf(ReportSourceReader.notesOf(List.of(note("Calm under pressure.")))))
                .isEqualTo("Calm under pressure.");
    }

    @Test
    @DisplayName("notes cut to their share leave no part of an address the cut landed in")
    void aCutNeverLeavesPartOfAContact() {
        List<NoteOnFile> notes = new ArrayList<>();
        String filler = "x".repeat(ReportSourceReader.MAX_NOTE_CHARACTERS - "- 3 Nov 2026: ".length() - 10);
        notes.add(note(filler + " jane.doe@example.com and +971 50 765 4321"));

        String written = ReportSourceReader.notesOf(notes);

        assertThat(written).hasSizeLessThanOrEqualTo(ReportSourceReader.MAX_NOTE_CHARACTERS)
                .doesNotContain("jane").doesNotContain("@exa").doesNotContain("765");
    }

    @Test
    @DisplayName("a note's own line breaks never join a number to the next line before its contacts are out")
    void aNotesLinesAreRedactedBeforeJoining() {
        String written = ReportSourceReader.notesOf(List.of(note("Mobile: +971 50 123 4567\n2019 2020 at Acme")));

        assertThat(written).isEqualTo("- 3 Nov 2026: Mobile: [phone removed] 2019 2020 at Acme");
    }

    private static TranscriptOnFile call(Instant startsAt, List<SpokenLine> lines) {
        return new TranscriptOnFile(UUID.randomUUID(), "Call", startsAt, lines);
    }

    private static NoteOnFile note(String body) {
        return new NoteOnFile(UUID.randomUUID(), PersonNoteKind.GENERAL, Instant.parse("2026-11-03T08:00:00Z"), null, body, null);
    }
}
