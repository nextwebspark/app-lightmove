package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** Where a value of a report's draft came from, as the review panel's chip names it. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ReportSource implements ApiValueEnum {

    /** The person's record: what the team entered or research filled. */
    RECORD("record"),
    /** The position's brief. */
    POSITION("position"),
    /** The researcher creating the report, or a value they changed on the review panel. */
    YOU("you"),
    /** The CV chosen for the report, read by the model and checked word for word against it. */
    CV("cv"),
    /** The Assessment tab's written report, as the team wrote or accepted it. */
    ASSESSMENT("assessment"),
    /** Written by the model from the CV, the calls and the notes, each part citing what it rests on. */
    AI("ai"),
    /** A call the position recorded, from a suggestion nobody has applied to the record yet. */
    CALL("call"),
    /** Nothing to fill it from: the researcher writes it, or it is left out. */
    NONE("none");

    private final String value;
}
