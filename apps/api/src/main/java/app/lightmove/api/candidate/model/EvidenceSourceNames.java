package app.lightmove.api.candidate.model;

import java.util.Map;
import java.util.UUID;

/**
 * What the sources a scorecard cites are called as they stand today: the note's author by their current name, the
 * document by its current category and title. A deleted note or document, or an author with no name, is named by its
 * kind alone.
 *
 * @param noteAuthors by note id, its author's name, for each live note whose author has one
 * @param documents   by document id, "{category} · {title}", for each document still on file
 */
public record EvidenceSourceNames(Map<UUID, String> noteAuthors, Map<UUID, String> documents) {

    public static final EvidenceSourceNames NONE = new EvidenceSourceNames(Map.of(), Map.of());

    static final String PROFILE = "LinkedIn profile";
    static final String NOTE = "Note";
    static final String CALL = "Call";
    static final String DOCUMENT = "Document";

    public EvidenceSourceNames {
        noteAuthors = Map.copyOf(noteAuthors);
        documents = Map.copyOf(documents);
    }

    public String labelOf(EvidenceSource source) {
        return switch (source.kind()) {
            case PROFILE -> PROFILE;
            case TRANSCRIPT -> CALL;
            case NOTE -> {
                String author = source.refId() == null ? null : noteAuthors.get(source.refId());
                yield author == null ? NOTE : NOTE + " · " + author;
            }
            case DOCUMENT -> source.refId() == null ? DOCUMENT : documents.getOrDefault(source.refId(), DOCUMENT);
        };
    }
}
