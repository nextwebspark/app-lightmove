package app.lightmove.api.candidate.model;

import app.lightmove.api.core.llm.model.PromptVersionRef;
import java.util.List;

/**
 * What the AI proposes for an assessment: a score and its evidence per competency, and the written report.
 *
 * @param answeredBy the prompt version that answered, kept beside each value it drafts so the person's decision on it
 *                   is counted against that version; null when the bundled file answered
 */
public record AiScorecardDraft(List<CriterionScore> scores, ScorecardReport report, PromptVersionRef answeredBy) {

    public AiScorecardDraft(List<CriterionScore> scores, ScorecardReport report) {
        this(scores, report, null);
    }
}
