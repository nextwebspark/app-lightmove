package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.CandidateFiling;
import app.lightmove.api.candidate.dto.CandidateResponse;

/** A candidate a door added, and what that filing created. */
public record FiledCandidate(CandidateResponse candidate, CandidateFiling filing) {}
