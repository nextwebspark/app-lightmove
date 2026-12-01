package app.lightmove.api.migration.model;

import app.lightmove.api.core.migration.constant.SourceSystem;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * What a bundle holds and what is wrong with it. {@code problems} lists the first {@code BundleValidator.MAX_LISTED};
 * {@code problemCount} counts them all. {@code source} is null when the manifest could not be read.
 */
public record BundleReport(@Nullable SourceSystem source, Map<String, Long> recordCounts,
                           List<BundleProblem> problems, long problemCount) {

    public boolean isValid() {
        return problemCount == 0;
    }
}
