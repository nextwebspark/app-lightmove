package app.lightmove.api.candidate.dto;

import java.time.Instant;

/**
 * One line of the AI decisions log: what the AI drafted on a score or section, what a person did with it, who and when.
 * Staff-only. {@code decidedByName} is named as the colleague stands today, never stored.
 *
 * @param panel     the criterion's panel, null for a report section
 * @param criterion the criterion's name as the brief or the assessment spells it, null for a report section
 * @param section   the report section, null for a criterion
 * @param outcome   {@code kept}, {@code changed}, {@code cleared}, or {@code scored}: a person scored a criterion the AI
 *                  found too little evidence for, which is no AI draft and never counted as one
 */
public record AssessmentAiDecisionResponse(
        String key,
        String panel,
        String criterion,
        String section,
        String outcome,
        Integer aiScore,
        Integer finalScore,
        Instant draftedAt,
        Instant decidedAt,
        String decidedByName
) {}
