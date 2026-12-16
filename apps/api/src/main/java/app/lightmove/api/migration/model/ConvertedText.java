package app.lightmove.api.migration.model;

import app.lightmove.api.common.constant.NoteFormat;

/**
 * A source body as Uncava stores it. {@code overflowed} says the body was cut to fit: the loader keeps the source's
 * whole text beside it as an attached original document (F6), so nothing is lost.
 */
public record ConvertedText(String text, NoteFormat format, boolean overflowed) {
}
