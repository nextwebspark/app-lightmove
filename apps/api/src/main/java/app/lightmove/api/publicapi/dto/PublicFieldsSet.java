package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "FieldsSet", description = "Which columns were given a value and which were cleared. The values "
        + "themselves are never answered: a position's own columns are not read through the API")
public record PublicFieldsSet(
        @Schema(description = "The keys given a value") List<String> set,
        @Schema(description = "The keys cleared") List<String> cleared
) {}
