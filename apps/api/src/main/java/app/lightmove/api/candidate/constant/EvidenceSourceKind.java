package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * What an AI-drafted score or report section rests on, and the letter its blocks carry in the prompt ({@code N1},
 * {@code T2}, …). Only a note or a call transcript records behaviour seen or heard (#1469, counsel decision C5).
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum EvidenceSourceKind implements ApiValueEnum {

    PROFILE("profile", "P", false),
    NOTE("note", "N", true),
    TRANSCRIPT("transcript", "T", true),
    DOCUMENT("document", "D", false);

    private final String value;
    private final String idPrefix;
    private final boolean evidencesBehaviour;
}
