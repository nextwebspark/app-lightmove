package app.lightmove.api.platformwording.dto;

import java.util.List;

/** Every editable text, and the release that serves now. */
public record WordingEntriesResponse(int liveVersion, List<WordingEntryResponse> entries) {
}
