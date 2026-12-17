package app.lightmove.api.triagecompany.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** The companies ticked on a stage page; the real ceiling is the configured bulk limit, not this {@code @Size}. */
public record TickedCompaniesRequest(
        @NotEmpty(message = "Tick at least one company")
        @Size(max = 1000, message = "Too many companies in one request")
        List<@NotNull UUID> triageCompanyIds
) {}
