package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.core.docx.model.TemplateFieldsBuilder;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** A score drawn in an uploaded template's own scale: its level's name, bar, symbols, and a flag for its column. */
final class RatingLevelFields {

    private RatingLevelFields() {
    }

    /** A score on a band's lower edge takes that band's level. */
    static TemplateFieldsBuilder levelsOf(BigDecimal score, TemplateRating rating, String accent,
                                          TemplateFieldsBuilder fields) {
        int level = 1;
        for (BigDecimal from : rating.bands()) {
            if (score.compareTo(from) >= 0) {
                level++;
            }
        }
        int levels = rating.levels().size();
        String named = rating.levels().get(level - 1);
        fields.text("level", named == null || named.isBlank() ? level + " of " + levels : named)
                .text("levelSymbols", "●".repeat(level) + "○".repeat(levels - level))
                .image("levelBar", CompetencyBarPainter.paint(BigDecimal.TEN.multiply(BigDecimal.valueOf(level))
                        .divide(BigDecimal.valueOf(levels), 1, RoundingMode.HALF_UP), accent));
        for (int each = 1; each <= levels; each++) {
            fields.flag("levelIs" + each, each == level);
        }
        return fields;
    }
}
