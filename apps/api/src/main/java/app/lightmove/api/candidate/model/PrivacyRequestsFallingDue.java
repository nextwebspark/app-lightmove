package app.lightmove.api.candidate.model;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** One workspace's open privacy requests claimed for their reminder by one scan, announced together. */
public record PrivacyRequestsFallingDue(UUID workspaceId, List<Request> requests) {

    public record Request(UUID requestId, UUID personId, LocalDate dueOn) {}
}
