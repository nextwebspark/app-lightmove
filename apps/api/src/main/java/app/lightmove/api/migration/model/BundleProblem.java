package app.lightmove.api.migration.model;

import app.lightmove.api.migration.constant.BundleProblemCode;
import org.jspecify.annotations.Nullable;

/**
 * One problem in a bundle: the file, its line (0 for the file as a whole), the source id of the record when it has
 * one, and the field. Never the value, so a report can be shown and logged without carrying anyone's data.
 */
public record BundleProblem(String file, long line, @Nullable String recordId, BundleProblemCode code,
                            @Nullable String field) {
}
