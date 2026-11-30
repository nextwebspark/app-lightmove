package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * What a person did with one AI draft on an assessment (#1469): confirmed as drafted, changed, or cleared. A criterion
 * the AI found too little evidence for and a person then scored is SCORED — their judgement, with no AI value behind it.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum AiDraftOutcome implements ApiValueEnum {

    KEPT("kept"),
    CHANGED("changed"),
    CLEARED("cleared"),
    SCORED("scored");

    private final String value;

    /** Whether a person decided on something the AI drafted, which is what the AI decisions log and its counts hold. */
    public boolean decidesAnAiDraft() {
        return this != SCORED;
    }
}
