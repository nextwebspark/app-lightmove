package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** Whether researchers can create reports in an uploaded template yet. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ReportTemplateStatus implements ApiValueEnum {

    /** Uploaded, being read or waiting for an admin to confirm what the reading was unsure of. */
    DRAFT("draft"),
    /** Published: researchers can pick it. */
    READY("ready");

    private final String value;
}
