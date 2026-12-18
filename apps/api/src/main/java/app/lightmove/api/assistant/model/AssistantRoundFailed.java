package app.lightmove.api.assistant.model;

/**
 * A model round that could not be had: the model failed on it, or the answer ran out of time before it.
 * The one failure an ask may still answer through, with what its tools had found.
 */
public class AssistantRoundFailed extends RuntimeException {

    private final boolean pastDeadline;

    public AssistantRoundFailed(String message, Throwable cause) {
        this(message, cause, false);
    }

    private AssistantRoundFailed(String message, Throwable cause, boolean pastDeadline) {
        super(message, cause);
        this.pastDeadline = pastDeadline;
    }

    public static AssistantRoundFailed pastDeadline(int round) {
        return new AssistantRoundFailed("The answer passed its deadline before round " + round, null, true);
    }

    public static AssistantRoundFailed pastDeadline(int round, Throwable cause) {
        return new AssistantRoundFailed("Round " + round + " failed and the answer passed its deadline", cause, true);
    }

    public boolean isPastDeadline() {
        return pastDeadline;
    }
}
