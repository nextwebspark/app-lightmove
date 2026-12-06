package app.lightmove.api.core.wording.model;

import app.lightmove.api.core.wording.constant.WordingKind;
import app.lightmove.api.core.wording.constant.WordingSurface;
import java.util.Set;

/**
 * One text people read, as the release shipped it. {@code placeholders} are the names inside braces that code fills
 * for each reader; {@code shippedSha256} tells an edit written against an older shipped text from a current one.
 */
public record WordingEntry(
        String key,
        String page,
        String area,
        WordingKind kind,
        WordingSurface surface,
        String shippedText,
        Set<String> placeholders,
        int maxLength,
        String shippedSha256
) {
}
