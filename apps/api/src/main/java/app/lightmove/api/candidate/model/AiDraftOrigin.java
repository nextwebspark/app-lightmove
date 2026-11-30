package app.lightmove.api.candidate.model;

import app.lightmove.api.core.llm.model.PromptVersionRef;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;

/**
 * Where one value still holding the AI's draft came from (V265): the prompt version that answered, and when.
 *
 * @param promptVersion null when the bundled file answered, so no version can be counted
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiDraftOrigin(String promptId, Integer promptVersion, Instant draftedAt) {

    public static AiDraftOrigin of(PromptVersionRef answeredBy, Instant draftedAt) {
        return answeredBy == null ? new AiDraftOrigin(null, null, draftedAt)
                : new AiDraftOrigin(answeredBy.promptId(), answeredBy.version(), draftedAt);
    }

    public PromptVersionRef answeredBy() {
        return promptId == null || promptVersion == null ? null : new PromptVersionRef(promptId, promptVersion);
    }
}
