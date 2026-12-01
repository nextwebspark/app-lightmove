package app.lightmove.api.enrichment.candidate.service;

import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import java.time.Instant;
import java.util.UUID;
import java.util.function.IntFunction;

/**
 * A document a prompt may quote from: its title, what it is, when its latest file was uploaded, and how to read its
 * text up to a number of characters. {@code textUpTo} answers null for one no text can be read from, which is then
 * left out. {@code documentId} and {@code uploadedAt} are null for an eval case's invented file.
 */
record DocumentToRead(UUID documentId, String title, PersonDocumentCategory category, Instant uploadedAt,
                      IntFunction<String> textUpTo) {}
