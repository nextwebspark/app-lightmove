package app.lightmove.api.candidate.model;

import java.time.LocalDate;
import java.util.UUID;

/** An open privacy request a week or less from its due date, announced once to the workspace's admins. */
public record PrivacyRequestFallingDue(UUID workspaceId, UUID requestId, UUID personId, LocalDate dueOn) {}
