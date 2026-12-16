package app.lightmove.api.candidate.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Where one candidate's answers leave them on the position (V280), staff only. {@code standing} is a
 * {@code ConsentChoiceStanding} token; {@code answeredAt}, {@code channel} and {@code noteId} are the deciding answer's,
 * null where none decides. {@code endsAt} is when a yes runs out, or an open request lapses; null for a yes lasting
 * while the position is open.
 */
public record PositionConsentRowResponse(UUID candidateId, UUID personId, String standing, Instant answeredAt,
                                         String channel, Instant endsAt, UUID noteId) {}
