package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** The market's companies matching a name, best match first. */
@Schema(name = "MarketCompanies")
public record PublicMarketCompanies(List<PublicMarketCompany> companies) {}
