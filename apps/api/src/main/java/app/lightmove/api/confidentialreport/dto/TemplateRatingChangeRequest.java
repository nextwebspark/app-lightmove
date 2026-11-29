package app.lightmove.api.confidentialreport.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** The scores out of 10 each level from the second starts at, and whether the rows are examples. */
public record TemplateRatingChangeRequest(@NotNull Long version, @NotNull @Size(max = 9) List<BigDecimal> bands,
                                          @NotNull Boolean examples) {}
