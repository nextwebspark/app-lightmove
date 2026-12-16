package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.AiDraftOutcome;
import java.util.List;

/**
 * One person's decision on one AI draft: what the AI held and what was kept. A criterion's text is its evidence.
 *
 * @param origin null for SCORED, which no AI drafted
 */
public record AiDraftDecision(String key, AiDraftOutcome outcome, Integer aiScore, String aiText,
                              List<EvidenceSource> aiSources, AiDraftOrigin origin, Integer finalScore,
                              String finalText) {

    public AiDraftDecision {
        aiSources = aiSources == null ? List.of() : List.copyOf(aiSources);
    }
}
