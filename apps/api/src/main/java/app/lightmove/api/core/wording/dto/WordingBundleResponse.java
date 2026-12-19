package app.lightmove.api.core.wording.dto;

import java.util.Map;

/** The edits the SPA's screens draw over their own shipped text, by key, and the release they come from. */
public record WordingBundleResponse(int version, Map<String, String> texts) {
}
