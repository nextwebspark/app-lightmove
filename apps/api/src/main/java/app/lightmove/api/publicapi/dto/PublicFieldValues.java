package app.lightmove.api.publicapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = false)
@Schema(name = "FieldValues", description = "Values for a position's own columns, by key. A key left out keeps its "
        + "value; an empty string or null clears it")
public record PublicFieldValues(
        @Schema(description = "Each column's new value, by its key", example = "{\"board_seat\":\"true\"}")
        @NotEmpty(message = "Name at least one column") @Size(max = 50, message = "At most 50 columns at once")
        Map<String, String> values
) {}
