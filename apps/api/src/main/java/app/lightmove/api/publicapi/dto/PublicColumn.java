package app.lightmove.api.publicapi.dto;

import app.lightmove.api.customcolumn.dto.CustomColumnDto;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Column", description = "One of a position's own columns, which its companies or executives fill in")
public record PublicColumn(
        @Schema(description = "The key a value is set under", example = "board_seat") String key,
        @Schema(description = "Its name on screen", example = "Board seat") String label,
        @Schema(description = "What it describes", allowableValues = {"company", "candidate"}) String target,
        @Schema(description = "What a value must be: any text, a number, a date as YYYY-MM-DD, or true or false",
                allowableValues = {"text", "number", "date", "boolean"}) String type
) {

    public static PublicColumn of(CustomColumnDto column) {
        return new PublicColumn(column.fieldKey(), column.label(), column.target(), column.dataType());
    }
}
