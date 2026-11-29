package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** What a part of an uploaded template shows when the report has nothing for it. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum TemplateIfEmpty implements ApiValueEnum {

    /** Its line, or its table row, is left out. */
    HIDE("hide"),
    /** "Not disclosed" in its place. */
    NOT_DISCLOSED("notDisclosed"),
    /** Left blank. */
    BLANK("blank");

    private final String value;
}
