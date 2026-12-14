package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * The answer a colleague records (V280): yes to every role (kept on file), yes to the named roles only, a no that stops
 * all contact, or none — taking back a yes recorded by mistake.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ConsentChoice implements ApiValueEnum {

    ALL_ROLES("all_roles"),
    THIS_ROLE("this_role"),
    DECLINED("declined"),
    NONE("none");

    private final String value;

    public boolean isYes() {
        return this == ALL_ROLES || this == THIS_ROLE;
    }
}
