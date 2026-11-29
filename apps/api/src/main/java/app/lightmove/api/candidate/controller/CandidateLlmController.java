package app.lightmove.api.candidate.controller;

import app.lightmove.api.candidate.dto.EmbedRequest;
import app.lightmove.api.candidate.dto.EmbedResponse;
import app.lightmove.api.candidate.service.CandidateEmbeddingService;
import app.lightmove.api.core.config.LlmRateLimitSettings;
import app.lightmove.api.core.ratelimit.service.LlmBudget;
import app.lightmove.api.core.ratelimit.service.LlmBudgetGuard;
import app.lightmove.api.core.security.model.AuthPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Proves the Google GenAI embedding call. Reads no workspace data, so authentication alone gates it; it is billed, so
 * it is capped per user by {@link LlmBudgetGuard} ({@link LlmRateLimitSettings}). The AI shortlist verdict that sat
 * beside it is gone (#1470): no model output may decide who is shortlisted or declined.
 */
@RestController
@RequestMapping("/api/v1/llm")
@RequiredArgsConstructor
public class CandidateLlmController {

    private final CandidateEmbeddingService embeddingService;
    private final LlmBudgetGuard llmBudget;

    @PostMapping("/embed")
    public EmbedResponse embed(@AuthenticationPrincipal AuthPrincipal principal,
                               @Valid @RequestBody EmbedRequest request) {
        llmBudget.require(LlmBudget.EMBED, principal.userId());
        float[] vector = embeddingService.embed(request.text());
        return new EmbedResponse(vector.length, vector);
    }
}
