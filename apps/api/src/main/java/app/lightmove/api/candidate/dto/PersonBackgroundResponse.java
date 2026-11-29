package app.lightmove.api.candidate.dto;

/**
 * The team's record of who an executive is — local-national status, citizenship and gender — read only by staff
 * (#1468). Each is null where nobody recorded it. {@code version} is the person's, sent back on a save.
 */
public record PersonBackgroundResponse(
        /** A {@code LocalNational} wire token; null is "not confirmed". */
        String localNational,
        /** Citizenship as an ISO 3166-1 alpha-2 code. */
        String nationality,
        /** A {@code Gender} wire token. */
        String gender,
        long version
) {}
