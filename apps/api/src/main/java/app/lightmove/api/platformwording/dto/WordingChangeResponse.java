package app.lightmove.api.platformwording.dto;

import app.lightmove.api.platformwording.model.WordingChange;

/** One text a release changed. */
public record WordingChangeResponse(String key, String from, String to) {

    public static WordingChangeResponse of(WordingChange change) {
        return new WordingChangeResponse(change.key(), change.from(), change.to());
    }
}
