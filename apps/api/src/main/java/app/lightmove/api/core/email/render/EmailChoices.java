package app.lightmove.api.core.email.render;

import java.util.List;

/**
 * Answers the email offers side by side as equals (V280): every one the same width and colour, so none is the easier
 * click — a no as easy as a yes (Art. 7(3)) — in the order given.
 */
public record EmailChoices(List<EmailAction> choices) implements EmailBlock {

    public EmailChoices {
        choices = List.copyOf(choices);
    }
}
