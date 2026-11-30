package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * A person's consent standing, one colour (#1475, E1): an objection (red) outranks a consent to keep on file (dark
 * green), which outranks a consent for a position (light green), then an ask still unanswered (orange), then nothing.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ConsentStandingTone implements ApiValueEnum {

    DO_NOT_CONTACT("do_not_contact"),
    KEEP_ON_FILE("keep_on_file"),
    FOR_A_POSITION("for_a_position"),
    ASKED("asked"),
    NO_CONSENT("no_consent");

    private final String value;
}
