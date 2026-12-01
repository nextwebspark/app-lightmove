package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.EvidenceSourceKind;
import app.lightmove.api.candidate.model.CandidateScorecard;
import app.lightmove.api.candidate.model.CriterionScore;
import app.lightmove.api.candidate.model.EvidenceSource;
import app.lightmove.api.candidate.model.EvidenceSourceNames;
import app.lightmove.api.candidate.model.PersonDocument;
import app.lightmove.api.candidate.model.PersonNote;
import app.lightmove.api.candidate.model.ReportSectionEvidence;
import app.lightmove.api.candidate.repository.PersonDocumentRepository;
import app.lightmove.api.candidate.repository.PersonNoteRepository;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.repository.UserRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Names a scorecard's sources at read time, in three lookups however many it cites. The scorecard stores only what a
 * source points at, so a colleague's name never outlives their rename or erasure in it (#1469).
 */
@Component
@RequiredArgsConstructor
class EvidenceSourceNaming {

    private final PersonNoteRepository notes;
    private final PersonDocumentRepository documents;
    private final UserRepository users;

    EvidenceSourceNames namesOf(UUID workspaceId, CandidateScorecard scorecard) {
        if (scorecard == null) {
            return EvidenceSourceNames.NONE;
        }
        List<EvidenceSource> cited = Stream.concat(
                        scorecard.getScores().stream().map(CriterionScore::sources),
                        scorecard.getReport().evidence().stream().map(ReportSectionEvidence::sources))
                .flatMap(List::stream)
                .toList();
        return new EvidenceSourceNames(noteAuthorsOf(workspaceId, idsOf(cited, EvidenceSourceKind.NOTE)),
                documentsOf(workspaceId, idsOf(cited, EvidenceSourceKind.DOCUMENT)));
    }

    private Map<UUID, String> noteAuthorsOf(UUID workspaceId, Set<UUID> noteIds) {
        if (noteIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, UUID> authorOf = notes.findByWorkspaceIdAndIdIn(workspaceId, noteIds).stream()
                .collect(Collectors.toMap(PersonNote::getId, PersonNote::getAuthorUserId));
        Map<UUID, String> nameOf = users.findAllById(Set.copyOf(authorOf.values())).stream()
                .filter(user -> user.getFullName() != null && !user.getFullName().isBlank())
                .collect(Collectors.toMap(User::getId, User::getFullName));
        Map<UUID, String> named = new HashMap<>();
        authorOf.forEach((noteId, authorId) -> {
            if (nameOf.containsKey(authorId)) {
                named.put(noteId, nameOf.get(authorId));
            }
        });
        return named;
    }

    private Map<UUID, String> documentsOf(UUID workspaceId, Set<UUID> documentIds) {
        return documentIds.isEmpty() ? Map.of() : documents.findByWorkspaceIdAndIdIn(workspaceId, documentIds).stream()
                .collect(Collectors.toMap(PersonDocument::getId,
                        document -> document.getCategory().label() + " · " + document.getTitle()));
    }

    private static Set<UUID> idsOf(List<EvidenceSource> cited, EvidenceSourceKind kind) {
        return cited.stream()
                .filter(source -> source.kind() == kind && source.refId() != null)
                .map(EvidenceSource::refId)
                .collect(Collectors.toSet());
    }
}
