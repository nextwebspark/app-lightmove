package app.lightmove.api.candidate.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The Background section's three choices, each replacing what is held; null clears one. {@code version} is the one
 * the editor opened with, so a teammate's save in between is refused rather than overwritten.
 */
public record UpdatePersonBackgroundRequest(
        /** A {@code LocalNational} wire token. */
        @Size(max = 24)
        String localNational,

        /** An ISO 3166-1 alpha-2 country code. */
        @Pattern(regexp = "^[A-Z]{2}$", message = "Choose a country from the list")
        String nationality,

        /** A {@code Gender} wire token. */
        @Size(max = 16)
        String gender,

        @NotNull(message = "Reload the profile and try again")
        Long version
) {}
