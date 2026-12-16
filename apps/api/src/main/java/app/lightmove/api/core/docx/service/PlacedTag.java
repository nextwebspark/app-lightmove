package app.lightmove.api.core.docx.service;

import app.lightmove.api.core.docx.model.TemplateTag;

/** A tag and the characters {@code [start, end)} it takes in its paragraph's text. */
record PlacedTag(TemplateTag tag, int start, int end) {}
