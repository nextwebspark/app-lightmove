package app.lightmove.api.core.audit.constant;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** The rule a {@code CANDIDATE_REMOVED} line names in its {@code reason}; a person's own removal names none. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum CandidateRemovalReason {

    SUPPRESSED_PROFILE("suppressed-profile");

    private final String value;

    /** Null for no reason, or one no rule writes. */
    public static CandidateRemovalReason fromValueOrNull(String value) {
        return Arrays.stream(values()).filter(reason -> reason.value.equals(value)).findFirst().orElse(null);
    }
}
