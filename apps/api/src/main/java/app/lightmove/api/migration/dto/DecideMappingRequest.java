package app.lightmove.api.migration.dto;

import app.lightmove.api.migration.constant.MappingKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** One choice of the Map step. {@code targetDetail} is a status's reason, a member's id or a tag's label. */
public record DecideMappingRequest(
        @NotNull MappingKind kind,
        @NotBlank @Size(max = 300) String sourceKey,
        @NotBlank @Size(max = 64) String target,
        @Size(max = 200) String targetDetail
) {
}
