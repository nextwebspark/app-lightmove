package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** How a part of an uploaded template is filled. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum TemplatePartKind implements ApiValueEnum {

    /** One value in place of the example or the blank. */
    VALUE("value"),
    /** A bullet repeated once per item. */
    LIST("list"),
    /**
     * Prose: from the assessment or the record where Uncava holds it, otherwise written by the AI to an instruction.
     */
    NARRATIVE("narrative"),
    /** A picture replaced: a logo or a photograph. */
    IMAGE("image"),
    /** Kept as the template has it: a label, a heading, a fixed sentence. */
    STATIC("static"),
    /** Something the reading could not place, kept as it is and named on the review page. */
    UNSUPPORTED("unsupported"),
    /** Left out of every report: an admin's word on a placeholder nothing fills. */
    REMOVED("removed");

    private final String value;

    /** Filled with something, rather than kept as the template has it. */
    public boolean fills() {
        return this != STATIC && this != UNSUPPORTED && this != REMOVED;
    }
}
