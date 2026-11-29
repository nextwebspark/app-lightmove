package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** What the review panel tells the researcher before they read the values. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum DraftNotice implements ApiValueEnum {

    /** The assessment is still a draft: its scores and written report go in as they are. */
    ASSESSMENT_DRAFT("assessmentDraft"),
    /** The CV's latest role has ended while the record has the person in another since. */
    CV_MAY_BE_OUT_OF_DATE("cvMayBeOutOfDate"),
    /** No CV was chosen: career and education come from the record, which can be out of date. */
    NO_CV("noCv"),
    /** The workspace keeps AI off assessments, so no part was read from the CV or written by the model. */
    AI_OFF("aiOff");

    private final String value;
}
