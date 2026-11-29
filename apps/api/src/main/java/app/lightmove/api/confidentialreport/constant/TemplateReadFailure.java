package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** Why an uploaded template's file could not be read. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum TemplateReadFailure implements ApiValueEnum {

    /** Its layout could not be walked: a part Word would open but this reader cannot. */
    UNREADABLE("unreadable"),
    /** More text than one reading takes. */
    TOO_LARGE("tooLarge"),
    AI_UNAVAILABLE("aiUnavailable"),
    /** The reading found no part Uncava could fill. */
    NOTHING_FOUND("nothingFound"),
    STOPPED_UNEXPECTEDLY("stoppedUnexpectedly");

    private final String value;
}
