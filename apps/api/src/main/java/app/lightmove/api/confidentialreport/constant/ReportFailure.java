package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** Why a draft could not be made, each with its own way on. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ReportFailure implements ApiValueEnum {

    /** The CV chosen has no text to read: a scanned image, say. Another CV, or none, will do. */
    CV_UNREADABLE("cvUnreadable"),
    /** The model could not be reached or failed; trying again later may work. */
    AI_UNAVAILABLE("aiUnavailable"),
    /** The person asked for their data not to be processed while it started: nothing was read or drafted. */
    PROCESSING_RESTRICTED("processingRestricted"),
    /** The worker stopped mid-draft three times over. */
    STOPPED_UNEXPECTEDLY("stoppedUnexpectedly");

    private final String value;
}
