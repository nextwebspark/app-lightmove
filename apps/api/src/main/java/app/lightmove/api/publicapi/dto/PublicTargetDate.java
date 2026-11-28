package app.lightmove.api.publicapi.dto;

import app.lightmove.api.core.validation.PlausibleDate;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/** A position's target date, or null to clear it. */
@Schema(name = "TargetDate")
@JsonIgnoreProperties(ignoreUnknown = false)
public record PublicTargetDate(
        @Schema(description = "When the hire is wanted by; null clears it") @PlausibleDate LocalDate targetDate
) {}
