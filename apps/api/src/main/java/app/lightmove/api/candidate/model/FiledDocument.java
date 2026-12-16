package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import java.time.Instant;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** One of a person's documents as another feature reads it: what it is, and its newest version's file. */
@NamedInterface(name = "api", propagate = false)
public record FiledDocument(UUID documentId, PersonDocumentCategory category, String title, boolean primaryCv,
                            UUID latestVersionId, StoredDocumentFile latest, Instant latestUploadedAt) {}
