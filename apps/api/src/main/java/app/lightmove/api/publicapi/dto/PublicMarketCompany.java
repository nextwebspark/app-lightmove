package app.lightmove.api.publicapi.dto;

import app.lightmove.api.strategy.dto.CompanySuggestion;
import io.swagger.v3.oas.annotations.media.Schema;

/** A company of the market (the company universe), and where this position already holds it, if it does. */
@Schema(name = "MarketCompany")
public record PublicMarketCompany(
        @Schema(description = "The company's market id: pass it to add the company to the position")
        String apolloAccountId,
        @Schema(description = "Its name", example = "ACWA Power") String name,
        @Schema(description = "Its industry", nullable = true) String industry,
        @Schema(description = "Its head-office city", nullable = true) String city,
        @Schema(description = "Its head-office country", nullable = true) String country,
        @Schema(description = "Its website", nullable = true) String website,
        @Schema(description = "Its headcount", nullable = true) Integer employees,
        @Schema(description = "The stage this position holds it at; null when the position does not hold it",
                allowableValues = {"inUniverse", "shortlisted", "declined"}, nullable = true)
        String positionStage
) {

    public static PublicMarketCompany of(CompanySuggestion company, String positionStage) {
        return new PublicMarketCompany(company.apolloAccountId(), company.companyName(), company.industry(),
                company.companyCity(), company.companyCountry(), company.website(), company.numEmployees(),
                positionStage);
    }
}
