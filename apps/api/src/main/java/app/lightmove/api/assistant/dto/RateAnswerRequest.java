package app.lightmove.api.assistant.dto;

import app.lightmove.api.assistant.constant.AnswerRating;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A thumb on one answer, and optionally why. */
public record RateAnswerRequest(
        @NotNull(message = "Say whether the answer helped")
        AnswerRating rating,

        @Size(max = 500, message = "Keep the reason to 500 characters")
        String reason
) {}
