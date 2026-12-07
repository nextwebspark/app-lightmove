package app.lightmove.api.candidate.dto;

import app.lightmove.api.candidate.model.DataRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Erase a person for good. {@code confirmName} is their full name as the admin typed it, case and outer spaces
 * forgiven. {@code suppress}, on unless sent false, puts their profile and every address on the suppression list so
 * no door files them again. The request fields, both optional, name the request being answered.
 */
public record ErasePersonRequest(
        @NotBlank @Size(max = 200) String confirmName,
        Boolean suppress,
        @Size(max = DataRequest.MAX_REFERENCE)
        @Pattern(regexp = DataRequest.REFERENCE_PATTERN, message = DataRequest.REFERENCE_RULE) String requestReference,
        LocalDate requestReceivedOn
) {}
