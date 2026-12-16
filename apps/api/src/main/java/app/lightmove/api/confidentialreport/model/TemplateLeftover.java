package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.TemplateLeftoverDecision;
import app.lightmove.api.confidentialreport.constant.TemplateLeftoverReason;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

/**
 * A paragraph no part fills that still reads like the template's example (its {@code text}, contacts taken out): the
 * template cannot be published until an admin keeps it or removes it.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateLeftover(String paragraph, String text, TemplateLeftoverReason reason,
                               @Nullable TemplateLeftoverDecision decision) {

    public TemplateLeftover decided(TemplateLeftoverDecision made) {
        return new TemplateLeftover(paragraph, text, reason, made);
    }

    public boolean removed() {
        return decision == TemplateLeftoverDecision.REMOVE;
    }
}
