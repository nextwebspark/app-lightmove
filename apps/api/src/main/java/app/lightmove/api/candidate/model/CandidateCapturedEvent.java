package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.CandidateFiling;
import java.util.UUID;

/**
 * The plugin captured an executive with a researchable profile URL; published after save, consumed after commit by the
 * enrichment worker. Carries the project id because every candidate finder is project-scoped, and what the capture
 * filed, which is all a take-back may undo.
 */
public record CandidateCapturedEvent(UUID candidateId, UUID projectId, String linkedinUrl, CandidateFiling filing) {}
