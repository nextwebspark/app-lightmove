package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** The template a report is written in: Standard, built in, or one of the workspace's own. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ReportTemplateKind implements ApiValueEnum {

    STANDARD("standard"),
    UPLOADED("uploaded");

    private final String value;
}
