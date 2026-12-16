package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Handoff", description = "A link to the screen in Uncava where a person does what a key or an AI "
        + "agent may not. It carries no token: whoever opens it signs in as themselves, and the screen's own "
        + "permissions apply")
public record PublicHandoff(
        @Schema(description = "What the link is for", example = "send_email") String action,
        @Schema(description = "What to call the link", example = "Email the executive from Uncava") String label,
        @Schema(description = "The address to open",
                example = "https://beta.uncava.com/projects/3f0c…/pipeline?candidate=9a1e…&section=outreach")
        String url
) {}
