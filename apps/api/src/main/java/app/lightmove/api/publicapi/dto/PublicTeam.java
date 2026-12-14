package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "Team", description = "The staff seated on a position; client representatives are left out")
public record PublicTeam(@Schema(description = "The team") List<PublicTeamMember> team) {}
