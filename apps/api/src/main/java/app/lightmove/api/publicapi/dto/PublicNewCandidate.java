package app.lightmove.api.publicapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * An executive to add to a position: every field a caller may set, and nothing else. Notes, contacts and the package
 * are a person's to add on screen.
 */
@Schema(name = "NewCandidate")
@JsonIgnoreProperties(ignoreUnknown = false)
public record PublicNewCandidate(
        @Schema(description = "Their full name", example = "Layla Haddad", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "A name is required")
        @Size(max = 200, message = "A name must be 200 characters or fewer")
        String fullName,
        @Schema(description = "Their current title", example = "Chief Financial Officer")
        @Size(max = 200, message = "A title must be 200 characters or fewer")
        String title,
        @Schema(description = "The position's company they work at: a Company's id from the companies route. "
                + "Omitted, they are added with no company")
        UUID companyId,
        @Schema(description = "A status key of the workspace's pipeline; the pipeline's first when omitted",
                example = "identified")
        @Size(max = 40, message = "A status key is at most 40 characters")
        String status,
        @Schema(description = "Their LinkedIn profile", example = "https://www.linkedin.com/in/layla-haddad")
        @Size(max = 500, message = "A link must be 500 characters or fewer")
        String linkedinUrl,
        @Schema(description = "The country they live in", example = "United Arab Emirates")
        @Size(max = 100, message = "A country must be 100 characters or fewer")
        String country,
        @Schema(description = "The city they live in", example = "Dubai")
        @Size(max = 100, message = "A city must be 100 characters or fewer")
        String city
) {}
