package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * Whether Assess with AI would draft anything: something is open, every score and section is the team's, or what is
 * open the AI has already read, with nothing filed on the executive since.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum AiDraftAvailability implements ApiValueEnum {

    OPEN("open"),
    NOTHING_LEFT("nothing_left"),
    NOTHING_NEW("nothing_new");

    private final String value;
}
