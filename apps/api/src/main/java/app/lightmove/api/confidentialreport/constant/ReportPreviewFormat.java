package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** What a preview downloads as ({@code ?format=}): a PDF where a converter is configured, else the Word file. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ReportPreviewFormat implements ApiValueEnum {

    PDF("pdf"),
    DOCX("docx");

    private final String value;
}
