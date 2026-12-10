package app.lightmove.api.candidate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A privacy request that arrived by email, phone or letter. {@code right} is copy, deletion, correction or other;
 * {@code reference} is optional and checked by {@code PersonDataRequests}, as an export's or an erasure's is.
 */
public record LogPrivacyRequestRequest(
        @NotNull UUID personId,
        @NotBlank String right,
        @NotNull LocalDate receivedOn,
        @Size(max = 200) String reference
) {}
