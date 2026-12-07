package app.lightmove.api.candidate.model;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * The request an admin is answering by an export or an erasure, as they logged it: the firm's own reference and the day
 * it arrived, either one optional. The reference goes in the audit log, so it is held to a code's characters, never a
 * name.
 */
public record DataRequest(@Nullable String reference, @Nullable LocalDate receivedOn) {

    public static final int MAX_REFERENCE = 40;
    public static final String REFERENCE_PATTERN = "([A-Za-z0-9][A-Za-z0-9._/#-]*)?";
    public static final String REFERENCE_RULE = "Use letters, numbers and . _ / # - only, never their name";
    public static final DataRequest NONE = new DataRequest(null, null);
}
