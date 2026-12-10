package app.lightmove.api.candidate.dto;

import app.lightmove.api.candidate.model.DataRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/** A privacy request that arrived by email, phone or letter; the reference is checked as an export's is. */
public record LogPrivacyRequestRequest(
        @NotNull UUID personId,
        @NotBlank String right,
        @NotNull LocalDate receivedOn,
        @Size(max = DataRequest.MAX_REFERENCE) String reference
) {}
