package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "Members", description = "The workspace's active staff, by name")
public record PublicMembers(@Schema(description = "The members") List<PublicMember> members) {}
