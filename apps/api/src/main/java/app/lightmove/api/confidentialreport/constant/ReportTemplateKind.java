package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** The template a report is written in. Standard is built in; uploaded templates come with step 4. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ReportTemplateKind implements ApiValueEnum {

    STANDARD("standard");

    private final String value;
}
