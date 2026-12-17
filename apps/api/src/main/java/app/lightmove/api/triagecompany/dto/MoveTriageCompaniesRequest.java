package app.lightmove.api.triagecompany.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Ticked companies, all moving to one stage; the real ceiling is the configured bulk limit, not this {@code @Size}. */
public record MoveTriageCompaniesRequest(
        @NotBlank
        @Size(max = 32)
        String status,

        @NotEmpty(message = "Tick at least one company")
        @Size(max = 1000, message = "Too many companies in one request")
        List<@NotNull @Valid CompanyStageMoveRequest> companies
) {}
