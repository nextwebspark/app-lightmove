package app.lightmove.api.migration.model;

import app.lightmove.api.core.config.MigrationSettings;
import java.util.List;

/** How a bundle of a given size is split: every part {@link MigrationSettings#PART_SIZE_BYTES} but the last. */
public record BundleParts(long sizeBytes) {

    public int count() {
        return (int) ((sizeBytes + MigrationSettings.PART_SIZE_BYTES - 1) / MigrationSettings.PART_SIZE_BYTES);
    }

    /** Zero for a number outside the bundle. */
    public int expectedSize(int partNumber) {
        int count = count();
        if (partNumber < 0 || partNumber >= count) {
            return 0;
        }
        if (partNumber < count - 1) {
            return MigrationSettings.PART_SIZE_BYTES;
        }
        return (int) (sizeBytes - (long) (count - 1) * MigrationSettings.PART_SIZE_BYTES);
    }

    /** Every part from 0 to the last, none missing, each the size its number calls for. */
    public boolean arrivedWhole(List<StoredPart> parts) {
        if (parts.size() != count()) {
            return false;
        }
        for (int index = 0; index < parts.size(); index++) {
            StoredPart part = parts.get(index);
            if (part.partNumber() != index || part.sizeBytes() != expectedSize(index)) {
                return false;
            }
        }
        return true;
    }
}
