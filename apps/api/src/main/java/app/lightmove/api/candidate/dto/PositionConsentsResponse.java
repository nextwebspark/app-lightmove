package app.lightmove.api.candidate.dto;

import java.util.List;

/** Every candidate's consent standing on a position; {@code trackConsent} false means the firm does not ask for it. */
public record PositionConsentsResponse(boolean trackConsent, List<PositionConsentRowResponse> rows) {}
