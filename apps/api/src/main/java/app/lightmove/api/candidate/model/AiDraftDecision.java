package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.AiDraftOutcome;
import java.util.List;

/**
 * One person's decision on one AI draft, as the scorecard saw it: what the AI held and what was kept. A criterion's text
 * is its evidence, a section's its words.
 *
 * @param origin   which prompt version drafted it and when; null for a value drafted before V265, or for SCORED
 */
public record AiDraftDecision(String key, AiDraftOutcome outcome, Integer aiScore, String aiText,
                              List<EvidenceSource> aiSources, AiDraftOrigin origin, Integer finalScore,
                              String finalText) {

    public AiDraftDecision {
        aiSources = aiSources == null ? List.of() : List.copyOf(aiSources);
    }
}
