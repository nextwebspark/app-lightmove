package app.lightmove.api.candidate.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One purpose on the drawer's Privacy block (#1267). {@code purpose}, {@code status} and {@code answeredVia} are
 * {@code ConsentPurpose}, {@code ConsentStatus} and {@code ConsentAnsweredVia} wire tokens; {@code requestOpenUntil}
 * is set while a request (or a renewal of a given consent) waits for an answer; {@code projectId} names the position
 * of a share or of a consent for a position. {@code channel} is a {@code ConsentChannel} token; {@code
 * evidenceDocumentId} names one of the person's documents and {@code evidenceText} is their words, staff-only like
 * the rest of the drawer; {@code noticeVersion} the firm's notice version they had (#1474). A choice recorded since
 * V280 is proved by {@code evidenceNoteId}, the person's note, and {@code evidenceDocumentIds}, their consent evidence.
 */
public record PersonConsentResponse(
        UUID id,
        String purpose,
        UUID projectId,
        String status,
        Instant requestedAt,
        String requestedByName,
        Instant requestOpenUntil,
        Instant answeredAt,
        String answeredVia,
        Instant validUntil,
        boolean clientNamed,
        String channel,
        UUID evidenceDocumentId,
        String evidenceText,
        String noticeVersion,
        UUID evidenceNoteId,
        List<UUID> evidenceDocumentIds
) {}
