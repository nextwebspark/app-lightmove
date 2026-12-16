package app.lightmove.api.platformwording.dto;

import app.lightmove.api.core.wording.constant.WordingKind;
import app.lightmove.api.core.wording.constant.WordingSurface;
import app.lightmove.api.platformwording.constant.WordingStatus;
import java.time.Instant;
import java.util.List;

/**
 * One text as the console lists it. {@code liveText} is the live release's edit, null where the shipped text serves
 * unedited; {@code servedText} is what readers get now. {@code draft} is null without one. The last change is the
 * latest release that changed this text, null if none has.
 */
public record WordingEntryResponse(
        String key,
        String page,
        String area,
        WordingKind kind,
        WordingSurface surface,
        String shippedText,
        String liveText,
        String servedText,
        WordingStatus status,
        List<String> placeholders,
        int maxLength,
        WordingDraftResponse draft,
        Integer lastChangedVersion,
        String lastChangedBy,
        Instant lastChangedAt
) {
}
