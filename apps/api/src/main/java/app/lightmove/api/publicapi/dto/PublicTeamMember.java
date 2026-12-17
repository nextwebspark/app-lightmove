package app.lightmove.api.publicapi.dto;

import app.lightmove.api.core.security.rbac.ProjectRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(name = "TeamMember", description = "A staff member seated on a position, who a task may be planned for")
public record PublicTeamMember(
        @Schema(description = "Their user id, as a task's assigneeUserId names them") UUID userId,
        @Schema(description = "Their name", example = "Sara Al-Mansour") String name,
        @Schema(description = "Their seat: LEAD runs the position, RESEARCHER works it") List<ProjectRole> roles
) {}
