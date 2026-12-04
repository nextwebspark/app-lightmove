package app.lightmove.api.confidentialreport.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * The template's rating scale: the levels lowest first, how a level is drawn, the score out of 10 each level from the
 * second starts at, what its rows name, and whether they are examples replaced by the position's competencies.
 */
public record TemplateRatingResponse(List<String> levels, String style, List<BigDecimal> bands, boolean examples,
                                     List<String> rows, boolean flagged, boolean confirmed) {}
