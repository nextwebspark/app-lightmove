package app.lightmove.api.task.model;

import java.util.List;
import org.springframework.modulith.NamedInterface;

/** A person's open tasks due before the digest's horizon, soonest first: everything late, today's, and the next days'. */
@NamedInterface(name = "api", propagate = false)
public record DueDigest(List<DueDigestLine> lines) {

    public DueDigest {
        lines = List.copyOf(lines);
    }
}
