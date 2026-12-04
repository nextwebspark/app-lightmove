package app.lightmove.api.core.docx.model;

/** One table row of a Word file ({@code d.t2.r3}), with how many cells it has. */
public record OutlineRow(String id, String table, int cells) {}
