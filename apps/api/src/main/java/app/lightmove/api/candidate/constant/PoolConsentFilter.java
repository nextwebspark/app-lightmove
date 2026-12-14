package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * The Candidates page's Consent filter (V280): where each person stands across every position, as
 * {@link ConsentChoiceStanding} reads them. A yes cleared as a mistake, or run out, is none.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum PoolConsentFilter implements ApiValueEnum {

    ALL_ROLES("all_roles"),
    NAMED_ROLES("named_roles"),
    NONE("none"),
    ASKED("asked"),
    DECLINED("declined"),

    /** #1478's per-purpose tokens, kept for one release and read as the standing each became. */
    KEEP_ON_FILE("keep_on_file"),
    MARKETING("marketing"),
    MANDATE("mandate"),
    SHARE_WITH_CLIENT("share_with_client");

    private final String value;
}
