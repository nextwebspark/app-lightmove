package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * What a person is asked to agree to (#1267). A share, and a consent for a position (#1474: to be held and considered
 * for that one search), are one position's; the others are the person's.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ConsentPurpose implements ApiValueEnum {

    KEEP_ON_FILE("keep_on_file"),
    MANDATE("mandate"),
    SHARE_WITH_CLIENT("share_with_client"),
    MARKETING("marketing");

    private final String value;
}
