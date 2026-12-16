package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.ConsentAnsweredVia;
import app.lightmove.api.candidate.constant.ConsentChannel;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.ConsentStatus;
import java.time.Instant;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * One line of the consent register (#1267): a person's standing on one purpose, and the words they were asked in; how
 * the last answer came and who recorded it, what kind of proof is on file (never the proof itself), and the notice
 * version. An answer recorded before V280 is proved by a document or their words; one since, by a note
 * ({@code evidenceNote}) and {@code evidenceFiles} consent evidence files.
 */
@NamedInterface(name = "api", propagate = false)
public record ConsentRegisterRow(
        UUID personId,
        String personName,
        ConsentPurpose purpose,
        String positionTitle,
        boolean clientNamed,
        ConsentStatus status,
        Instant requestedAt,
        String requestedByName,
        Instant answeredAt,
        ConsentAnsweredVia answeredVia,
        Instant validUntil,
        String wordingVersion,
        String wording,
        ConsentChannel answeredChannel,
        boolean evidenceDocument,
        boolean evidenceWords,
        boolean evidenceNote,
        int evidenceFiles,
        String recordedByName,
        String noticeVersion
) implements ConsentRegisterLine {}
