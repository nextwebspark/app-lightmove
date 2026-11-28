package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * How far an executive would move for a role, labelled as the Compensation editor offers it. Null is "not
 * established"; {@link #NONE} is a recorded no.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum Mobility implements ApiValueEnum {

    NONE("none", "Not open to relocating"),

    COUNTRY("country", "Open within the country"),

    REGION("region", "Open within the region"),

    INTERNATIONAL("international", "Open internationally");

    private final String value;
    private final String label;
}
