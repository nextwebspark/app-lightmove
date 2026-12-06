package app.lightmove.api.core.wording.model;

import java.util.Map;

/** The wording release that serves: its number and every edited text in it, by key. */
public record LiveWording(int version, Map<String, WordingOverride> overrides) {

    /** What serves when no release can be read: the shipped text of everything. */
    public static final LiveWording SHIPPED = new LiveWording(0, Map.of());
}
