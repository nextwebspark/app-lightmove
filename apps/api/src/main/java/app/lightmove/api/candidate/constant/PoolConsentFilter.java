package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** The Candidates page's Valid consent filter (#1478): a consent in force for one purpose, or none in force at all. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum PoolConsentFilter implements ApiValueEnum {

    KEEP_ON_FILE("keep_on_file"),
    MANDATE("mandate"),
    SHARE_WITH_CLIENT("share_with_client"),
    MARKETING("marketing"),
    NONE("none");

    private final String value;
}
