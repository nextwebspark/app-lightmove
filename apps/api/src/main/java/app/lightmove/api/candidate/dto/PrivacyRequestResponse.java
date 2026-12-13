package app.lightmove.api.candidate.dto;

import java.time.LocalDate;
import java.util.UUID;

/** One open privacy request; the person is null once they are gone. */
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
