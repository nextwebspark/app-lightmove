package app.lightmove.api.core.docx.model;

import org.jspecify.annotations.Nullable;

/**
 * One paragraph of a Word file as a reader is shown it: an id that names it in the body ({@code d.p12}), a header
 * ({@code h1.p3}) or a footer ({@code f1.p1}); its text; its style; whether it is a list item, holds a picture or sits
 * in a text box; and the table row and cell it is in, if any ({@code d.t2.r3}, cell from 1).
 */
public record OutlineParagraph(String id, String text, @Nullable String style, boolean listItem, boolean picture,
                               boolean textBox, @Nullable String row, int cell) {}
