package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** Where a confidential report is: being drafted, waiting for review, created, or failed. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ReportStatus implements ApiValueEnum {

    /** Asked for; the worker has not taken it yet. */
    QUEUED("queued"),
    /** The worker is reading the sources and drafting the values. */
    RUNNING("running"),
    /** Drafted, waiting for a researcher to review it and create the report. */
    REVIEW("review"),
    /** Filed as a person document; its draft is kept for Edit and re-create. */
    CREATED("created"),
    /** The draft could not be made; {@link ReportFailure} says why. */
    FAILED("failed");

    private final String value;
}
