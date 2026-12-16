package app.lightmove.api.candidate.model;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** One workspace's open privacy requests claimed for their reminder by one scan, announced together. */
@NamedInterface(name = "api", propagate = false)
public record PrivacyRequestsFallingDue(UUID workspaceId, List<Request> requests) {

    @NamedInterface(name = "api", propagate = false)
    public record Request(UUID requestId, UUID personId, LocalDate dueOn) {}
}
