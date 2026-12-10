package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** What a privacy request asks the firm to do. The privacy page asks for a copy or a deletion; an admin logs any. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum RequestedRight implements ApiValueEnum {

    COPY("copy"),
    DELETION("deletion"),
    CORRECTION("correction"),
    OTHER("other");

    private final String value;
}
