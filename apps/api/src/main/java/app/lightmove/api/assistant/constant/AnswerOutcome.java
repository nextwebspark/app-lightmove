package app.lightmove.api.assistant.constant;

/**
 * How an ask ended: answered, asked its questions back, stopped by a failed round with a card to show, or ran out of
 * time; {@code FAILED} saved nothing. The {@code outcome} tag of the assistant's meters.
 */
public enum AnswerOutcome {
    ANSWERED,
    ASKED,
    STOPPED,
    DEADLINE,
    FAILED
}
