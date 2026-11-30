package app.lightmove.api.candidate.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * An answer the person gave another way, recorded by a colleague. {@code purpose} is a {@code ConsentPurpose} token,
 * {@code answer} {@code given}, {@code declined} or {@code withdrawn}. {@code projectId} names the position of a share;
 * {@code projectIds} the positions a consent for a position covers, one row each (#1474). {@code answeredAt} is when, to
 * the minute; an older client sends {@code answeredOn} alone. {@code channel} is a {@code ConsentChannel} token other
 * than {@code privacy_page}.
 */
public record RecordConsentRequest(@NotBlank String purpose, UUID projectId, @Size(max = 20) List<UUID> projectIds,
                                   @NotBlank String answer, LocalDate answeredOn, Instant answeredAt,
                                   String channel, @Valid ConsentEvidenceRequest evidence) {

    @Override
    public String toString() {
        return "RecordConsentRequest[purpose=" + purpose + ", answer=" + answer + ", evidence=<redacted>]";
    }
}
