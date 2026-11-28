package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** How many companies an add filed, and how many it skipped: already held, gone from the market, or off-limits. */
@Schema(name = "CompaniesAdded")
public record PublicCompaniesAdded(int added, int skipped) {}
