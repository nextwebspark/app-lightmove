package app.lightmove.api.task.model;

import java.time.Instant;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** One task the digest may name: what, on whom, for which position, and when it is due. */
@NamedInterface(name = "api", propagate = false)
public record DueDigestLine(String title, UUID personId, String executiveName, UUID candidateId,
                            UUID projectId, String positionTitle, Instant dueAt) {}
