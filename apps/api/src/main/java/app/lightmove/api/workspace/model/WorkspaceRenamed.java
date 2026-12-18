package app.lightmove.api.workspace.model;

import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** Signup's Back renamed the firm, inside the same transaction, so a seeded name still the old one can follow it. */
@NamedInterface(name = "api", propagate = false)
public record WorkspaceRenamed(UUID workspaceId, String previousName, String name) {
}
