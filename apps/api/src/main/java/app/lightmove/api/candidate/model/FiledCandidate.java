package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.CandidateFiling;
import app.lightmove.api.candidate.dto.CandidateResponse;
import org.springframework.modulith.NamedInterface;

/** A candidate a door added, and what that filing created. */
@NamedInterface(name = "api", propagate = false)
public record FiledCandidate(CandidateResponse candidate, CandidateFiling filing) {}
