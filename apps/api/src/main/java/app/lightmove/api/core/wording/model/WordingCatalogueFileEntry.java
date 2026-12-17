package app.lightmove.api.core.wording.model;

/** One text of a catalogue file. {@code surface} and {@code maxLength} are optional: screens, and the kind's own. */
public record WordingCatalogueFileEntry(
        String key,
        String page,
        String area,
        String kind,
        String surface,
        String text,
        Integer maxLength
) {
}
