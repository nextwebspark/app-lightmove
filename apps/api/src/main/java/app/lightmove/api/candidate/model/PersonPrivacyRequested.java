package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.PrivacyRequestKind;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * A person objected, or asked for a copy or a deletion, from their privacy page (#923); or a colleague recorded their
 * objection (B16), who is then {@code actorUserId} and is not told of their own act. Ids only.
 */
@NamedInterface(name = "api", propagate = false)
public record PersonPrivacyRequested(UUID workspaceId, UUID personId, PrivacyRequestKind kind, UUID actorUserId) {

    public PersonPrivacyRequested(UUID workspaceId, UUID personId, PrivacyRequestKind kind) {
        this(workspaceId, personId, kind, null);
    }
}
