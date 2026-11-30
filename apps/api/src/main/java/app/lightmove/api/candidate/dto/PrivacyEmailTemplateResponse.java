package app.lightmove.api.candidate.dto;

import java.time.Instant;
import java.util.List;

/**
 * A privacy email's words (#1477): the firm's own when {@code custom}, else Uncava's default, which
 * {@code defaultSubject} and {@code defaultBody} always carry for Reset. {@code variables} are the names a
 * {@code {{name}}} may use.
 */
public record PrivacyEmailTemplateResponse(
        String kind,
        String subject,
        String body,
        boolean custom,
        String defaultSubject,
        String defaultBody,
        List<String> variables,
        String updatedByName,
        Instant updatedAt
) {}
