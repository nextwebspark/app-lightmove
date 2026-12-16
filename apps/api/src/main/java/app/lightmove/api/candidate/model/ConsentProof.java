package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.ConsentChannel;
import java.util.List;
import java.util.UUID;

/**
 * What an answer's record says beyond the answer (#1474, V280): how it came, its proof (a document, their words, or a
 * note and files) and the notice version it was given under; {@code NONE} for a request or a lapse.
 */
public record ConsentProof(ConsentChannel channel, UUID evidenceDocumentId, String evidenceText,
                           String noticeVersion, UUID evidenceNoteId, List<UUID> evidenceDocumentIds) {

    public static final ConsentProof NONE = new ConsentProof(null, null, null, null, null, List.of());

    public ConsentProof {
        evidenceDocumentIds = evidenceDocumentIds == null ? List.of() : List.copyOf(evidenceDocumentIds);
    }

    public static ConsentProof onTheirPage(String noticeVersion) {
        return new ConsentProof(ConsentChannel.PRIVACY_PAGE, null, null, noticeVersion, null, List.of());
    }

    /** A yes withdrawn by their objection, through the channel it came by (none when the team recorded it). */
    public static ConsentProof ofObjection(ConsentChannel channel, String noticeVersion) {
        return new ConsentProof(channel, null, null, noticeVersion, null, List.of());
    }

    /** An answer recorded by hand before V280: one document or their words. */
    public static ConsentProof byHand(ConsentChannel channel, UUID evidenceDocumentId, String evidenceText,
                                      String noticeVersion) {
        return new ConsentProof(channel, evidenceDocumentId, evidenceText, noticeVersion, null, List.of());
    }

    /** A recorded choice (V280): the note written with it, and the consent evidence files beside it. */
    public static ConsentProof ofChoice(ConsentChannel channel, String noticeVersion, UUID evidenceNoteId,
                                        List<UUID> evidenceDocumentIds) {
        return new ConsentProof(channel, null, null, noticeVersion, evidenceNoteId, evidenceDocumentIds);
    }

    /** The files as a Postgres array literal, which a uuid never needs quoting in. */
    public String evidenceDocumentIdsLiteral() {
        return "{" + String.join(",", evidenceDocumentIds.stream().map(UUID::toString).toList()) + "}";
    }
}
