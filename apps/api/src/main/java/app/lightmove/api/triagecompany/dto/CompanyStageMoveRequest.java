package app.lightmove.api.triagecompany.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * {@code executiveIds} names who the company carries, absent the server's choice. No count cap, only the JSON body's:
 * an Undo sends back whatever the move took, however many that was.
 */
public record CompanyStageMoveRequest(
        @NotNull
        UUID triageCompanyId,

        List<@NotNull UUID> executiveIds
) {}
