package app.lightmove.api.platformwording.constant;

/**
 * Where a text stands against what shipped. {@code SHIPPED_TEXT_CHANGED}: a release changed the shipped text after
 * the edit was published, and the edit still serves. {@code EDIT_SET_ASIDE}: the shipped text's placeholders changed,
 * so the edit cannot be filled in and the shipped text serves.
 */
public enum WordingStatus {
    SHIPPED,
    EDITED,
    SHIPPED_TEXT_CHANGED,
    EDIT_SET_ASIDE
}
