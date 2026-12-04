package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** What a field of an uploaded template holds, and so the kinds of part it can fill. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum TemplateFieldShape implements ApiValueEnum {

    TEXT("text"),
    PROSE("prose"),
    LIST("list"),
    REPEAT("repeat"),
    IMAGE("image");

    private final String value;
}
