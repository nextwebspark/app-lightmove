package app.lightmove.api.retention.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * One batch of an admin's Delete: at most {@code limit} people, so no request outlives a gateway's timeout and the
 * screen never erases more than the number the admin confirmed.
 */
public record NeverContactedEraseRequest(@NotNull @Min(1) @Max(NeverContactedEraseRequest.MAX_BATCH) Integer limit) {

    public static final int MAX_BATCH = 25;
}
