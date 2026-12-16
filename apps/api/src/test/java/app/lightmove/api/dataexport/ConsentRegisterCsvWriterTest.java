package app.lightmove.api.dataexport;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.ConsentAnsweredVia;
import app.lightmove.api.candidate.constant.ConsentChannel;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.ConsentStatus;
import app.lightmove.api.candidate.constant.ContactStopKind;
import app.lightmove.api.candidate.model.ConsentRegisterLine;
import app.lightmove.api.candidate.model.ConsentRegisterRow;
import app.lightmove.api.candidate.model.ObjectionRegisterRow;
import app.lightmove.api.dataexport.service.ConsentRegisterCsvWriter;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The consent register's evidence and recorder columns (V280): the kind of proof, never the proof, and who. */
class ConsentRegisterCsvWriterTest {

    private static final Instant ANSWERED = Instant.parse("2026-12-01T10:00:00Z");

    private final ConsentRegisterCsvWriter writer = new ConsentRegisterCsvWriter();

    @Test
    @DisplayName("evidence names a note and counts its files, and an answer on their page is proved by the page")
    void evidenceNamesTheKindOfProof() {
        List<Map<String, String>> lines = linesOf(List.of(
                byHand(true, 0, false, false),
                byHand(true, 2, false, false),
                byHand(false, 2, false, false),
                byHand(false, 0, true, false),
                byHand(false, 0, false, true),
                onTheirPage()));

        assertThat(lines.stream().map(line -> line.get("Evidence")).toList())
                .containsExactly("Note", "Note · 2 files", "2 files", "1 file", "Their words", "Their page");
    }

    @Test
    @DisplayName("Recorded by names the colleague for an answer by hand, and the person for their own")
    void recordedByNamesWhoRecorded() {
        List<Map<String, String>> lines = linesOf(List.of(
                byHand(true, 0, false, false),
                onTheirPage(),
                new ObjectionRegisterRow(UUID.randomUUID(), "Omar Farouk", ContactStopKind.OPTED_OUT_BY_EMAIL,
                        ANSWERED, null),
                new ObjectionRegisterRow(UUID.randomUUID(), "Priya Raman", ContactStopKind.RECORDED_BY_TEAM,
                        ANSWERED, "Sam Lee")));

        assertThat(lines.stream().map(line -> line.get("Recorded by")).toList())
                .containsExactly("Sam Lee", "The person", "The person", "Sam Lee");
    }

    private static ConsentRegisterRow byHand(boolean note, int files, boolean legacyDocument, boolean legacyWords) {
        return new ConsentRegisterRow(UUID.randomUUID(), "Noor Haddad", ConsentPurpose.KEEP_ON_FILE, null, false,
                ConsentStatus.GIVEN, null, null, ANSWERED, ConsentAnsweredVia.BY_HAND, null, null, null,
                ConsentChannel.PHONE, legacyDocument, legacyWords, note, files, "Sam Lee", null);
    }

    private static ConsentRegisterRow onTheirPage() {
        return new ConsentRegisterRow(UUID.randomUUID(), "Dana Haddad", ConsentPurpose.KEEP_ON_FILE, null, false,
                ConsentStatus.GIVEN, ANSWERED, "Sam Lee", ANSWERED, ConsentAnsweredVia.PAGE, null, "2026-12-06",
                "We would keep your details on file for 24 months.", ConsentChannel.PRIVACY_PAGE, false, false,
                false, 0, null, "2026-09");
    }

    /** Each line after the header, keyed by the header's own names, so a column's place is never assumed. */
    private List<Map<String, String>> linesOf(List<ConsentRegisterLine> rows) {
        List<List<String>> lines = Arrays.stream(writer.write(rows).replace("﻿", "").split("\r\n"))
                .map(line -> Arrays.asList(line.split(",", -1)))
                .toList();
        List<String> headers = lines.getFirst();
        return lines.subList(1, lines.size()).stream()
                .map(line -> IntStream.range(0, headers.size()).boxed()
                        .collect(Collectors.toMap(headers::get, line::get)))
                .toList();
    }
}
