package app.lightmove.api.triagecompany.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Ticked companies leaving the mandate with everyone mapped at them. {@code expectedExecutives} is the total the
 * confirmation named; the real ceiling is the configured bulk limit, not this {@code @Size}.
 */
public record RemoveTriageCompaniesRequest(
        @NotEmpty(message = "Tick at least one company")
        @Size(max = 1000, message = "Too many companies in one request")
        List<@NotNull UUID> triageCompanyIds,

        @PositiveOrZero
        long expectedExecutives
) {}
