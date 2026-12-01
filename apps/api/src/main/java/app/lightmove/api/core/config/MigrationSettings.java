package app.lightmove.api.core.config;

import java.time.Duration;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.util.unit.DataSize;

/** A firm's data migration, run from the platform console (docs/migration-console.md) — {@code lightmove.migration.*}. */
public record MigrationSettings(
        /** The largest bundle one migration takes, all its parts together. */
        @DefaultValue(MigrationSettings.DEFAULT_MAX_BUNDLE_SIZE) DataSize maxBundleSize,

        /** How often an instance looks for an uploaded export to check. */
        @DefaultValue(MigrationSettings.DEFAULT_CHECK_TICK) Duration checkTick,

        /** A check whose instance stopped touching it this long ago is taken again by another. */
        @DefaultValue(MigrationSettings.DEFAULT_CHECK_STALE_AFTER) Duration checkStaleAfter
) {

    /** Each part of an upload is this size, the last one at most: well under Cloud Run's 32 MiB request limit. */
    public static final int PART_SIZE_BYTES = 8 * 1024 * 1024;

    static final String DEFAULT_MAX_BUNDLE_SIZE = "2GB";
    static final String DEFAULT_CHECK_TICK = "30s";
    static final String DEFAULT_CHECK_STALE_AFTER = "15m";

    public static MigrationSettings defaults() {
        return new MigrationSettings(DataSize.parse(DEFAULT_MAX_BUNDLE_SIZE),
                DurationStyle.detectAndParse(DEFAULT_CHECK_TICK), DurationStyle.detectAndParse(DEFAULT_CHECK_STALE_AFTER));
    }
}
