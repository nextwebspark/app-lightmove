package app.lightmove.api.publicapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Market companies to add to a position, all at one stage. */
@Schema(name = "NewCompanies")
@JsonIgnoreProperties(ignoreUnknown = false)
public record PublicNewCompanies(
        @Schema(description = "Market ids, from the market search", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty(message = "Name at least one company")
        @Size(max = 100, message = "Add at most 100 companies in one request")
        List<@NotBlank(message = "A market id cannot be blank") @Size(max = 64) String> apolloAccountIds,
        @Schema(description = "The stage they land at; inUniverse when omitted",
                allowableValues = {"inUniverse", "shortlisted", "declined"})
        @Pattern(regexp = "inUniverse|shortlisted|declined", message = "The stage is inUniverse, shortlisted or declined")
        String stage
) {}
