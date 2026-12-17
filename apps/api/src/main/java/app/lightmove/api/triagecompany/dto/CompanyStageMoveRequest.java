package app.lightmove.api.triagecompany.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** One company of a bulk move. {@code executiveIds} names who it carries — absent, everyone still at its old stage. */
public record CompanyStageMoveRequest(
        @NotNull
        UUID triageCompanyId,

        @Size(max = 500)
        List<@NotNull UUID> executiveIds
) {}
