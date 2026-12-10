package app.lightmove.api.candidate.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * One open privacy request. {@code personId} and {@code personName} are null once the person is gone; {@code right} is
 * copy, deletion, correction or other, {@code source} privacy_page or logged, and {@code loggedByName} who logged it.
 */
public record PrivacyRequestResponse(
        UUID id,
        UUID personId,
        String personName,
        String right,
        String source,
        String loggedByName,
        String reference,
        LocalDate receivedOn,
        LocalDate dueOn
) {}
