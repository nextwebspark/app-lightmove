package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** Where reading an uploaded template's file has got to. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum TemplateReadStatus implements ApiValueEnum {

    QUEUED("queued"),
    READING("reading"),
    /** Read and tagged: the review page shows what fills each part. */
    READ("read"),
    /** {@link TemplateReadFailure} says why. */
    FAILED("failed");

    private final String value;
}
