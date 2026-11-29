package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.model.Candidate;
import app.lightmove.api.candidate.model.CandidateMaterial;
import app.lightmove.api.candidate.model.DocumentOnFile;
import app.lightmove.api.candidate.model.NoteOnFile;
import app.lightmove.api.candidate.model.NoteViewpoint;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.PersonDocumentVersion;
import app.lightmove.api.candidate.model.PersonNote;
import app.lightmove.api.candidate.model.StoredDocumentFile;
import app.lightmove.api.candidate.model.TranscriptOnFile;
import app.lightmove.api.candidate.repository.CandidateRepository;
import app.lightmove.api.candidate.repository.PersonDocumentRepository;
import app.lightmove.api.candidate.repository.PersonDocumentVersionRepository;
import app.lightmove.api.candidate.repository.PersonNoteRepository;
import app.lightmove.api.common.note.NoteText;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.repository.UserRepository;
import java.io.InputStream;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the AI runs on an executive read beyond the profile: the person's documents, shared by every position
 * mapping them, and the notes this position reads — its own and those about no position. Reading here audits
 * nothing; the run that asked does.
 */
@Service
@RequiredArgsConstructor
public class CandidateMaterialService {

    /** The primary CV first, then a CV, then the rest by kind, each kind newest first. */
    private static final Comparator<DocumentOnFile> READING_ORDER = Comparator
            .comparing(DocumentOnFile::primaryCv).reversed()
            .thenComparing(DocumentOnFile::category)
            .thenComparing(DocumentOnFile::uploadedAt, Comparator.reverseOrder());

    private final CandidateRepository candidates;
    private final PersonNoteRepository notes;
    private final PersonDocumentRepository documents;
    private final PersonDocumentVersionRepository versions;
    private final PersonDocumentService documentFiles;
    private final MeetingTranscriptLookup transcripts;
    private final UserRepository users;

    /** Nothing when the executive is gone. */
    @Transactional(readOnly = true)
    public CandidateMaterial materialOf(UUID projectId, UUID candidateId) {
        return candidates.findByIdAndProjectId(candidateId, projectId)
                .map(Candidate::getPerson)
                .map(person -> materialOf(person, projectId))
                .orElse(CandidateMaterial.NONE);
    }

    /** The calls this position recorded with the executive, newest first, while each one's note is live. */
    @Transactional(readOnly = true)
    public List<TranscriptOnFile> transcriptsOf(UUID projectId, UUID candidateId) {
        return candidates.findByIdAndProjectId(candidateId, projectId)
                .map(Candidate::getPerson)
                .map(person -> transcripts.transcriptsOf(person.getWorkspaceId(), projectId, person.getId(), notes
                        .findReadableNewestFirst(person.getWorkspaceId(), person.getId(),
                                NoteViewpoint.position(projectId))
                        .stream()
                        .map(PersonNote::getId)
                        .toList()))
                .orElse(List.of());
    }

    public InputStream open(StoredDocumentFile file) {
        return documentFiles.open(file);
    }

    private CandidateMaterial materialOf(Person person, UUID projectId) {
        List<PersonNote> readable = notes
                .findReadableNewestFirst(person.getWorkspaceId(), person.getId(), NoteViewpoint.position(projectId));
        Map<UUID, String> authorNames = authorNamesOf(readable);
        List<NoteOnFile> written = readable.stream()
                .map(note -> new NoteOnFile(note.getId(), note.getKind(), note.happenedAt(), note.getProjectTitle(),
                        NoteText.forPrompt(note.getBody()), note.getOutcome(),
                        authorNames.get(note.getAuthorUserId())))
                .toList();
        Map<UUID, PersonDocumentVersion> latest = new LinkedHashMap<>();
        versions.findByPersonIdOrderByVersionNoDesc(person.getId())
                .forEach(version -> latest.putIfAbsent(version.getDocumentId(), version));
        List<DocumentOnFile> filed = documents.findByWorkspaceIdAndPersonId(person.getWorkspaceId(), person.getId())
                .stream()
                .filter(document -> latest.containsKey(document.getId()))
                .map(document -> {
                    PersonDocumentVersion version = latest.get(document.getId());
                    return new DocumentOnFile(document.getId(), document.getTitle(), document.getCategory(), document.isPrimaryCv(),
                            version.getUploadedAt(), version.toStoredFile(false));
                })
                .sorted(READING_ORDER)
                .toList();
        return new CandidateMaterial(written, filed);
    }

    private Map<UUID, String> authorNamesOf(List<PersonNote> readable) {
        List<UUID> authorIds = readable.stream().map(PersonNote::getAuthorUserId).filter(Objects::nonNull)
                .distinct().toList();
        return authorIds.isEmpty() ? Map.of() : users.findAllById(authorIds).stream()
                .filter(user -> user.getFullName() != null && !user.getFullName().isBlank())
                .collect(Collectors.toMap(User::getId, User::getFullName));
    }
}
