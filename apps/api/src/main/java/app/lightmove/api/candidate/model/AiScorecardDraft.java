package app.lightmove.api.candidate.model;

import app.lightmove.api.core.llm.model.PromptVersionRef;
import java.util.List;
import org.springframework.modulith.NamedInterface;

/**
 * What the AI proposes for an assessment: a score and its evidence per competency, and the written report.
 *
 * @param answeredBy what each decision on a drafted value is counted against; null when the bundled file answered
 */
@NamedInterface(name = "api", propagate = false)
public record AiScorecardDraft(List<CriterionScore> scores, ScorecardReport report, PromptVersionRef answeredBy) {}
