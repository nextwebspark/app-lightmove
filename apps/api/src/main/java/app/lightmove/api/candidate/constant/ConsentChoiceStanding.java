package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * Where a person's answers leave them, on one position or across all of them: a no outranks a yes to every role, which
 * outranks a yes to named roles, then a request still open, then nothing.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ConsentChoiceStanding implements ApiValueEnum {

    DECLINED("declined"),
    ALL_ROLES("all_roles"),
    THIS_ROLE("this_role"),
    ASKED("asked"),
    NONE("none");

    private final String value;
}
