package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * The single values a draft holds, in the order the review panel lists them; career and education are lists. Who
 * prepared it is not one: the report names whoever creates it, from their own account.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum DraftFieldKey implements ApiValueEnum {

    POSITION_TITLE("positionTitle"),
    CLIENT("client"),
    CANDIDATE_NAME("candidateName"),
    CURRENT_ROLE("currentRole"),
    LOCATION("location"),
    NATIONALITY("nationality"),
    CONTACT("contact"),
    LANGUAGES("languages"),
    NOTICE_PERIOD("noticePeriod"),
    AVAILABLE_FROM("availableFrom"),
    MOBILITY("mobility"),
    SUMMARY("summary"),
    BRINGS("brings"),
    WORKING_STYLE("workingStyle"),
    MOTIVATION("motivation");

    private final String value;
}
