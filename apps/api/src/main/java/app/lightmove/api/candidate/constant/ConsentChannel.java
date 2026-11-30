package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** How an answer reached the firm (#1474): the person's own page, or the way a colleague says it came. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ConsentChannel implements ApiValueEnum {

    PRIVACY_PAGE("privacy_page"),
    EMAIL("email"),
    PHONE("phone"),
    MEETING("meeting"),
    MESSAGE("message"),
    IN_WRITING("in_writing");

    private final String value;
}
