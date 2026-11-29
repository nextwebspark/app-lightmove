package app.lightmove.api.candidate.dto;

import jakarta.validation.constraints.NotNull;

/**
 * The Background section's three choices, each replacing what is held; null clears one. {@code version} is the one
 * the editor opened with, so a teammate's save in between is refused rather than overwritten. Each value has one rule,
 * in {@code PersonBackgroundService}: a known token, or a known ISO country code.
 */
public record UpdatePersonBackgroundRequest(
        /** A {@code LocalNational} wire token. */
        String localNational,

        /** An ISO 3166-1 alpha-2 country code. */
        String nationality,

        /** A {@code Gender} wire token. */
        String gender,

        @NotNull(message = "Reload the profile and try again")
        Long version
) {}
