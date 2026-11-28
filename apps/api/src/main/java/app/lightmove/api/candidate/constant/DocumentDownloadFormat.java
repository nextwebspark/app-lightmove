package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** What a version downloads as ({@code ?format=}): the file as it was uploaded, or a PDF of it. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum DocumentDownloadFormat implements ApiValueEnum {

    ORIGINAL("original"),
    PDF("pdf");

    private final String value;
}
