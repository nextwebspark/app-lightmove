package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * The level names lowest first (null keeps them), the scores out of 10 each level from the second starts at, and
 * whether the rows are examples.
 */
public record TemplateRatingChangeRequest(@NotNull Long version, @Size(min = 2, max = 10) List<String> levels,
                                          @NotNull @Size(max = 9) List<BigDecimal> bands,
                                          @NotNull Boolean examples) {}
