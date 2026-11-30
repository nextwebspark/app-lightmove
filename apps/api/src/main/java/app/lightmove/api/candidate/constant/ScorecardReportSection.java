package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** The five sections of an assessment's written report, spelled as the API and the SPA spell them. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ScorecardReportSection implements ApiValueEnum {

    CAREER_SUMMARY("careerSummary"),
    CORE_VALUE("coreValue"),
    CONCERNS("concerns"),
    WORKING_STYLE("workingStyle"),
    MOTIVATION("motivation");

    private static final String DRAFT_KEY_PREFIX = "report:";

    private final String value;

    /** How {@code ai_drafted} and the AI decisions log name this section. */
    public String draftKey() {
        return DRAFT_KEY_PREFIX + value;
    }

    public static Optional<ScorecardReportSection> ofDraftKey(String key) {
        return Arrays.stream(values()).filter(section -> section.draftKey().equals(key)).findFirst();
    }
}
