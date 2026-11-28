package app.lightmove.api.assistant.model;

import java.util.List;

/**
 * The person's answer to a turn's proposed changes. Written before any change runs, with no results, so a second
 * confirmation is refused while the first is under way; the results follow once each change has run.
 */
public record ChangesOutcome(List<AppliedChange> results, boolean complete) {

    public static ChangesOutcome underWay() {
        return new ChangesOutcome(List.of(), false);
    }
}
