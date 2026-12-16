package app.lightmove.api.publicapi.capability;

import app.lightmove.api.candidate.model.StoredDocumentFile;
import java.io.InputStream;

/** A document's file on its way out: what it is, and its bytes. */
public record DocumentFile(StoredDocumentFile file, InputStream content) {}
