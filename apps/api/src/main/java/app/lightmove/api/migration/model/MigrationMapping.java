package app.lightmove.api.migration.model;

import app.lightmove.api.migration.constant.MappingKind;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** One answer of a migration's Map step (V267): proposed while {@code decidedAt} is null, then an operator's. */
public record MigrationMapping(MappingKind kind, String sourceKey, @Nullable String target,
                               @Nullable String targetDetail, @Nullable String decidedByName,
                               @Nullable Instant decidedAt) {

    public static MigrationMapping proposed(MappingKind kind, String sourceKey, @Nullable String target,
                                            @Nullable String targetDetail) {
        return new MigrationMapping(kind, sourceKey, target, targetDetail, null, null);
    }
}
