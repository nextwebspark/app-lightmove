package app.lightmove.api.assistant.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One change the model proposed, stored on its turn and run only when the person confirms it: the capability that
 * would make it, its target, the value, and the sentence the person reads. The person can confirm only what is stored
 * here, never a change named in the request that confirms it.
 */
public record ProposedChange(
        String capability,
        UUID targetId,
        String targetName,
        String value,
        @Nullable UUID reasonId,
        @Nullable String note,
        String summary
) {}
