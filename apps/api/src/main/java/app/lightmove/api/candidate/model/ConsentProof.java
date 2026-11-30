package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.ConsentChannel;
import java.util.UUID;

/**
 * What an answer's record says beyond the answer (#1474): how it came, what proves it — a document among the person's
 * own, or their words — and the version of the firm's notice the person had been told under. {@code NONE} for a
 * request or a lapse, which nobody answered.
 */
public record ConsentProof(ConsentChannel channel, UUID evidenceDocumentId, String evidenceText,
                           String noticeVersion) {

    public static final ConsentProof NONE = new ConsentProof(null, null, null, null);

    public static ConsentProof onTheirPage(String noticeVersion) {
        return new ConsentProof(ConsentChannel.PRIVACY_PAGE, null, null, noticeVersion);
    }
}
