package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** What an admin made of text left as the template has it. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum TemplateLeftoverDecision implements ApiValueEnum {

    /** Every report prints it as the template has it. */
    KEEP("keep"),
    /** Taken out of the tagged copy, so no report prints it. */
    REMOVE("remove");

    private final String value;
}
