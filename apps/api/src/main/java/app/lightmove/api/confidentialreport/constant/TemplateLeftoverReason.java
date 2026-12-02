package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** Why text no part fills would reach a client as the template has it. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum TemplateLeftoverReason implements ApiValueEnum {

    /** Example words or figures: "xxx", "00/0000", "Company Name", "Lorem ipsum". */
    PLACEHOLDER("placeholder"),
    /** An email address or phone number: whoever wrote the template, never the report's own consultant. */
    CONTACT("contact");

    private final String value;
}
