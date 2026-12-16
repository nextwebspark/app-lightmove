package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.DocumentDownloadFormat;
import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.candidate.dto.PersonDocumentResponse;
import app.lightmove.api.candidate.dto.PersonDocumentUploadResponse;
import app.lightmove.api.candidate.dto.PersonDocumentVersionResponse;
import app.lightmove.api.candidate.dto.UpdatePersonDocumentRequest;
import app.lightmove.api.candidate.model.AttachableDocument;
import app.lightmove.api.candidate.model.FiledDocument;
import app.lightmove.api.candidate.model.FiledPersonDocument;
import app.lightmove.api.candidate.model.PdfDocumentFile;
import app.lightmove.api.candidate.model.PersonDocument;
import app.lightmove.api.candidate.model.PersonDocumentVersion;
import app.lightmove.api.candidate.model.StagedDocumentFile;
import app.lightmove.api.candidate.model.StoredDocumentFile;
import app.lightmove.api.candidate.repository.PersonDocumentRepository;
import app.lightmove.api.candidate.repository.PersonDocumentVersionRepository;
import app.lightmove.api.candidate.repository.PersonRepository;
import app.lightmove.api.core.constant.ApiValueEnum;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.config.PersonDocumentSettings;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.ratelimit.service.RateLimitGuard;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.rbac.WorkspaceAccess;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import app.lightmove.api.core.storage.service.DocumentStore;
import app.lightmove.api.core.text.service.FileNameSanitizer;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.InputStreamSource;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * A person's documents — CV, cover letter, references — shared by every mandate that maps them and read
 * by staff only (decision D1). An upload is checked by its bytes, hashed and written to storage before
 * any row exists, then filed by {@link PersonDocumentWriter}; a filing that fails takes its file back
 * out, and a removal deletes its files only once the rows are gone, so a crash between the two leaves
 * an unreferenced object, never a row pointing at nothing.
 */
@Slf4j
@Service
@NamedInterface(name = "api", propagate = false)
public class PersonDocumentService {

    private static final String PERSON_TARGET = "person";
    private static final String FALLBACK_FILE_NAME = "document";
    private static final Comparator<PersonDocumentResponse> CARD_ORDER =
            Comparator.comparing(PersonDocumentResponse::primaryCv).reversed()
                    .thenComparing(card -> ApiValueEnum.fromValue(PersonDocumentCategory.class, card.category()))
                    .thenComparing(PersonDocumentService::latestUploadOf, Comparator.reverseOrder());

    private final PersonRepository people;
    private final PersonDocumentRepository documents;
    private final PersonDocumentVersionRepository versions;
    private final PersonDocumentWriter writer;
    private final DocumentStore store;
    private final UserRepository users;
    private final WorkspaceAccess workspaceAccess;
    private final AuditService audit;
    private final PersonDocumentSettings settings;
    private final PositionRedaction positionRedaction;
    private final PdfConverter pdfConverter;
    private final RateLimitGuard rateLimit;
    private final PersonConsentStore consents;

    public PersonDocumentService(PersonRepository people, PersonDocumentRepository documents,
                                 PersonDocumentVersionRepository versions, PersonDocumentWriter writer,
                                 DocumentStore store, UserRepository users, WorkspaceAccess workspaceAccess,
                                 AuditService audit, LightMoveProperties properties,
                                 PositionRedaction positionRedaction, PdfConverter pdfConverter,
                                 RateLimitGuard rateLimit, PersonConsentStore consents) {
        this.people = people;
        this.documents = documents;
        this.versions = versions;
        this.writer = writer;
        this.store = store;
        this.users = users;
        this.workspaceAccess = workspaceAccess;
        this.audit = audit;
        this.settings = properties.personDocuments();
        this.positionRedaction = positionRedaction;
        this.pdfConverter = pdfConverter;
        this.rateLimit = rateLimit;
        this.consents = consents;
    }

    @Transactional(readOnly = true)
    public List<PersonDocumentResponse> list(UUID userId, UUID workspaceId, UUID personId) {
        people.requireInWorkspace(personId, workspaceId);
        List<PersonDocument> found = documents.findByWorkspaceIdAndPersonId(workspaceId, personId);
        Map<UUID, List<PersonDocumentVersion>> stacks = versions.findByPersonIdOrderByVersionNoDesc(personId)
                .stream().collect(Collectors.groupingBy(PersonDocumentVersion::getDocumentId));
        Map<UUID, User> named = usersOf(found, stacks.values().stream().flatMap(List::stream).toList());
        boolean mayRemoveAny = mayRemoveAny(userId, workspaceId);
        return positionRedaction.documentsFor(userId, workspaceId, found.stream()
                .map(document -> toDto(document, stacks.getOrDefault(document.getId(), List.of()), named, userId,
                        mayRemoveAny))
                .sorted(CARD_ORDER)
                .toList());
    }

    /**
     * {@code projectId} is the position the upload came through, null on the workspace's routes. Unless
     * {@code asNewDocument}, a file named like one already on the person becomes its next version.
     */
    public PersonDocumentUploadResponse upload(UUID userId, UUID workspaceId, UUID personId, UUID projectId,
                                               MultipartFile file, String category, boolean asNewDocument,
                                               HttpServletRequest httpRequest) {
        people.requireInWorkspace(personId, workspaceId);
        PersonDocumentCategory filedAs = ApiValueEnum.parse(PersonDocumentCategory.class, category, null,
                "document category");
        if (filedAs == PersonDocumentCategory.CONFIDENTIAL_REPORT) {
            throw PersonDocumentWriter.onlyFiledAsReport();
        }
        StagedDocumentFile staged = stage(workspaceId, personId, file);
        FiledPersonDocument filed = fileOrDiscard(staged,
                () -> writer.file(userId, workspaceId, personId, projectId, staged, filedAs, asNewDocument));
        return recorded(userId, workspaceId, personId, filed, httpRequest);
    }

    public PersonDocumentUploadResponse uploadVersion(UUID userId, UUID workspaceId, UUID personId,
                                                      UUID documentId, UUID projectId, MultipartFile file,
                                                      HttpServletRequest httpRequest) {
        documents.requireOnPerson(documentId, workspaceId, personId);
        StagedDocumentFile staged = stage(workspaceId, personId, file);
        FiledPersonDocument filed = fileOrDiscard(staged,
                () -> writer.addVersion(userId, workspaceId, personId, documentId, projectId, staged));
        return recorded(userId, workspaceId, personId, filed, httpRequest);
    }

    /**
     * A file Uncava made (a confidential report): the next version of {@code documentId} while it is on the person,
     * else a document of its own. Never refused as a duplicate: one made again from the same draft is made on purpose.
     */
    public PersonDocumentUploadResponse fileGenerated(UUID userId, UUID workspaceId, UUID personId, UUID projectId,
                                                      @Nullable UUID documentId, String title, String fileName,
                                                      byte[] content, PersonDocumentCategory category,
                                                      HttpServletRequest httpRequest) {
        people.requireInWorkspace(personId, workspaceId);
        StagedDocumentFile staged = stageGenerated(workspaceId, personId, fileName, content);
        boolean stacks = documentId != null
                && documents.findByIdAndWorkspaceIdAndPersonId(documentId, workspaceId, personId).isPresent();
        FiledPersonDocument filed = fileOrDiscard(staged, () -> stacks
                ? writer.addGeneratedVersion(userId, workspaceId, personId, documentId, projectId, staged)
                : writer.fileGenerated(userId, workspaceId, personId, projectId, staged, category, title));
        return recorded(userId, workspaceId, personId, filed, httpRequest);
    }

    /** Renaming, recategorising and the CV mark are anyone's who reaches the person, and no timeline line. */
    @Transactional
    public PersonDocumentResponse update(UUID userId, UUID workspaceId, UUID personId, UUID documentId,
                                         UpdatePersonDocumentRequest request, HttpServletRequest httpRequest) {
        people.requireInWorkspace(personId, workspaceId);
        PersonDocumentCategory category = ApiValueEnum.parse(PersonDocumentCategory.class, request.category(),
                null, "document category");
        PersonDocument document = writer.update(workspaceId, personId, documentId, request.title(), category,
                request.primaryCv());
        audit.event(ProjectEventType.PERSON_DOCUMENT_UPDATED).actor(userId).workspace(workspaceId)
                .target(PERSON_TARGET, personId).from(httpRequest)
                .detail("documentId", documentId.toString())
                .record();
        return cardOf(userId, workspaceId, document);
    }

    public void remove(UUID userId, UUID workspaceId, UUID personId, UUID documentId, UUID projectId,
                       HttpServletRequest httpRequest) {
        refuseConsentEvidence(documentId);
        List<String> keys = writer.remove(userId, workspaceId, personId, documentId, projectId,
                mayRemoveAny(userId, workspaceId));
        keys.forEach(this::deleteQuietly);
        audit.event(ProjectEventType.PERSON_DOCUMENT_REMOVED).actor(userId).workspace(workspaceId)
                .target(PERSON_TARGET, personId).from(httpRequest)
                .detail("documentId", documentId.toString())
                .record();
    }

    public void removeVersion(UUID userId, UUID workspaceId, UUID personId, UUID documentId, UUID versionId,
                              UUID projectId, HttpServletRequest httpRequest) {
        refuseConsentEvidence(documentId);
        List<String> keys = writer.removeVersion(userId, workspaceId, personId, documentId, versionId, projectId,
                mayRemoveAny(userId, workspaceId));
        keys.forEach(this::deleteQuietly);
        audit.event(ProjectEventType.PERSON_DOCUMENT_VERSION_REMOVED).actor(userId).workspace(workspaceId)
                .target(PERSON_TARGET, personId).from(httpRequest)
                .detail("documentId", documentId.toString())
                .detail("versionId", versionId.toString())
                .record();
    }

    /**
     * A file that proves a consent (#1474) stays while the consent it proves does: deleting it would leave the record
     * saying how the person answered with nothing to show for it. The person's erasure still takes both.
     */
    private void refuseConsentEvidence(UUID documentId) {
        if (consents.isEvidence(documentId)) {
            throw ApiException.of(ErrorCode.CONSENT_EVIDENCE_IN_USE);
        }
    }

    /** The version's file, and an audit event saying it left: a CV downloaded is a CV out of the app. */
    @Transactional(readOnly = true)
    public StoredDocumentFile fileOf(UUID userId, UUID workspaceId, UUID personId, UUID documentId, UUID versionId,
                                     boolean preview, HttpServletRequest httpRequest) {
        PersonDocumentVersion version = versionOn(workspaceId, personId, documentId, versionId);
        recordDownload(userId, workspaceId, personId, version, preview, DocumentDownloadFormat.ORIGINAL, httpRequest);
        return version.toStoredFile(isPreviewable(version.getContentType()));
    }

    /**
     * The version as a PDF, audited as a download: a Word, ODT or RTF file converted on the way out, a PDF as it is,
     * anything else refused. Nothing converted is kept, and no transaction is held while the converter works.
     */
    public PdfDocumentFile pdfOf(UUID userId, UUID workspaceId, UUID personId, UUID documentId, UUID versionId,
                                 HttpServletRequest httpRequest) {
        PersonDocumentVersion version = versionOn(workspaceId, personId, documentId, versionId);
        DocumentFormat format = DocumentFormat.ofContentType(version.getContentType())
                .filter(accepted -> accepted == DocumentFormat.PDF || pdfConverter.converts(accepted))
                .orElseThrow(() -> ApiException.of(ErrorCode.DOCUMENT_PDF_FORMAT_UNSUPPORTED));
        StoredDocumentFile stored = version.toStoredFile(true);
        String fileName = pdfNameOf(version.getFileName());
        if (format == DocumentFormat.PDF) {
            recordDownload(userId, workspaceId, personId, version, false, DocumentDownloadFormat.PDF, httpRequest);
            return new PdfDocumentFile(fileName, stored.sizeBytes(), () -> open(stored));
        }
        rateLimit.checkDocumentPdfConversion(userId, httpRequest);
        byte[] pdf = converted(stored, format);
        recordDownload(userId, workspaceId, personId, version, false, DocumentDownloadFormat.PDF, httpRequest);
        return new PdfDocumentFile(fileName, pdf.length, () -> new ByteArrayInputStream(pdf));
    }

    /** The person's documents in the Documents panel's order, each with its newest version; none is audited. */
    @Transactional(readOnly = true)
    public List<FiledDocument> filedDocumentsOf(UUID workspaceId, UUID personId) {
        Map<UUID, PersonDocumentVersion> newest = versions.findByPersonIdOrderByVersionNoDesc(personId).stream()
                .collect(Collectors.toMap(PersonDocumentVersion::getDocumentId, Function.identity(),
                        (latest, older) -> latest));
        return documents.findByWorkspaceIdAndPersonId(workspaceId, personId).stream()
                .filter(document -> newest.containsKey(document.getId()))
                .map(document -> {
                    PersonDocumentVersion latest = newest.get(document.getId());
                    return new FiledDocument(document.getId(), document.getCategory(), document.getTitle(),
                            document.isPrimaryCv(), latest.getId(),
                            latest.toStoredFile(isPreviewable(latest.getContentType())), latest.getUploadedAt());
                })
                .sorted(Comparator.comparing(FiledDocument::primaryCv).reversed()
                        .thenComparing(FiledDocument::category)
                        .thenComparing(FiledDocument::latestUploadedAt, Comparator.reverseOrder()))
                .toList();
    }

    /**
     * A version that left inside another document's PDF, on its own trail as that document's download would be:
     * {@code carrierId} is the document whose PDF carried it.
     */
    public void recordCarriedInPdf(UUID userId, UUID workspaceId, UUID personId, AttachableDocument carried,
                                   UUID carrierId, HttpServletRequest httpRequest) {
        audit.event(ProjectEventType.PERSON_DOCUMENT_DOWNLOADED).actor(userId).workspace(workspaceId)
                .target(PERSON_TARGET, personId).from(httpRequest)
                .detail("documentId", carried.documentId().toString())
                .detail("versionId", carried.versionId().toString())
                .detail("preview", Boolean.FALSE.toString())
                .detail("format", DocumentDownloadFormat.PDF.value())
                .detail("carriedBy", carrierId.toString())
                .record();
    }

    /**
     * A version of the person's document an email is to carry, to be copied under the email's own key. Nothing is
     * audited here: what leaves is the email, and its send records each document it carried.
     */
    @Transactional(readOnly = true)
    public Optional<AttachableDocument> attachableVersionOf(UUID workspaceId, UUID personId, UUID versionId) {
        return versionOnFile(workspaceId, personId, versionId, document -> true);
    }

    /** As {@link #attachableVersionOf}, for several versions in one read; one not on the person's file is left out. */
    @Transactional(readOnly = true)
    public List<AttachableDocument> attachableVersionsOf(UUID workspaceId, UUID personId,
                                                         Collection<UUID> versionIds) {
        if (versionIds.isEmpty()) {
            return List.of();
        }
        Set<UUID> onFile = documents.findByWorkspaceIdAndPersonId(workspaceId, personId).stream()
                .map(PersonDocument::getId)
                .collect(Collectors.toSet());
        return versions.findAllById(versionIds).stream()
                .filter(version -> version.getPersonId().equals(personId))
                .filter(version -> onFile.contains(version.getDocumentId()))
                .map(version -> new AttachableDocument(version.getDocumentId(), version.getId(), version.getSha256(),
                        version.toStoredFile(isPreviewable(version.getContentType()))))
                .toList();
    }

    /** As {@link #attachableVersionOf}, only where its document is filed as a CV: never a report or a reference. */
    @Transactional(readOnly = true)
    public Optional<AttachableDocument> attachableCvVersionOf(UUID workspaceId, UUID personId, UUID versionId) {
        return versionOnFile(workspaceId, personId, versionId,
                document -> document.getCategory() == PersonDocumentCategory.CV);
    }

    public InputStream open(StoredDocumentFile file) {
        try {
            return store.open(file.storageKey());
        } catch (IOException failure) {
            throw new UncheckedIOException("could not open a stored person document", failure);
        }
    }

    private Optional<AttachableDocument> versionOnFile(UUID workspaceId, UUID personId, UUID versionId,
                                                       Predicate<PersonDocument> filedAs) {
        return versions.findById(versionId)
                .filter(version -> version.getPersonId().equals(personId))
                .filter(version -> documents.findByIdAndWorkspaceIdAndPersonId(version.getDocumentId(), workspaceId,
                        personId).filter(filedAs).isPresent())
                .map(version -> new AttachableDocument(version.getDocumentId(), version.getId(), version.getSha256(),
                        version.toStoredFile(isPreviewable(version.getContentType()))));
    }

    private PersonDocumentVersion versionOn(UUID workspaceId, UUID personId, UUID documentId, UUID versionId) {
        people.requireInWorkspace(personId, workspaceId);
        documents.requireOnPerson(documentId, workspaceId, personId);
        return versions.findByIdAndDocumentId(versionId, documentId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    private void recordDownload(UUID userId, UUID workspaceId, UUID personId, PersonDocumentVersion version,
                                boolean preview, DocumentDownloadFormat format, HttpServletRequest httpRequest) {
        audit.event(ProjectEventType.PERSON_DOCUMENT_DOWNLOADED).actor(userId).workspace(workspaceId)
                .target(PERSON_TARGET, personId).from(httpRequest)
                .detail("documentId", version.getDocumentId().toString())
                .detail("versionId", version.getId().toString())
                .detail("preview", Boolean.toString(preview))
                .detail("format", format.value())
                .record();
    }

    private byte[] converted(StoredDocumentFile file, DocumentFormat format) {
        try (InputStream source = store.open(file.storageKey())) {
            return pdfConverter.toPdf(source, format);
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read a stored person document", failure);
        }
    }

    private PersonDocumentUploadResponse recorded(UUID userId, UUID workspaceId, UUID personId,
                                                  FiledPersonDocument filed, HttpServletRequest httpRequest) {
        ProjectEventType event = switch (filed.outcome()) {
            case CREATED -> ProjectEventType.PERSON_DOCUMENT_ADDED;
            case NEW_VERSION -> ProjectEventType.PERSON_DOCUMENT_VERSION_ADDED;
        };
        audit.event(event).actor(userId).workspace(workspaceId)
                .target(PERSON_TARGET, personId).from(httpRequest)
                .detail("documentId", filed.document().getId().toString())
                .record();
        return new PersonDocumentUploadResponse(filed.outcome().value(),
                cardOf(userId, workspaceId, documents.requireOnPerson(filed.document().getId(), workspaceId,
                        personId)));
    }

    private FiledPersonDocument fileOrDiscard(StagedDocumentFile staged,
                                              Supplier<FiledPersonDocument> filing) {
        try {
            return filing.get();
        } catch (RuntimeException failure) {
            deleteQuietly(staged.storageKey());
            throw failure;
        }
    }

    /**
     * Read twice from the container's spooled copy rather than held in memory: once for the format, the
     * hash and the duplicate check, and once more into storage only if all three pass.
     */
    private StagedDocumentFile stage(UUID workspaceId, UUID personId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.userFacing(ErrorCode.VALIDATION_FAILED, "Choose a file to upload");
        }
        if (file.getSize() > settings.maxFileSizeBytes()) {
            throw new ApiException(ErrorCode.FILE_TOO_LARGE,
                    "upload of " + file.getSize() + " bytes exceeds " + settings.maxFileSizeBytes());
        }
        String fileName = FileNameSanitizer.sanitize(file.getOriginalFilename(), FALLBACK_FILE_NAME);
        DocumentFormat format;
        String sha256;
        try (DigestInputStream content = new DigestInputStream(file.getInputStream(), sha256Digest())) {
            byte[] header = content.readNBytes(DocumentFormat.HEADER_LENGTH);
            format = DocumentFormat.detect(fileName, header).orElseThrow(() -> new ApiException(
                    ErrorCode.UNSUPPORTED_FILE_TYPE, "rejected " + DocumentFormat.extensionOf(fileName)
                    + " upload whose bytes match no accepted format"));
            content.transferTo(OutputStream.nullOutputStream());
            sha256 = HexFormat.of().formatHex(content.getMessageDigest().digest());
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read an uploaded person document", failure);
        }
        versions.findFirstByPersonIdAndSha256(personId, sha256).ifPresent(existing -> {
            throw ApiException.withProperty(ErrorCode.PERSON_DOCUMENT_DUPLICATE, "duplicateOf",
                    Map.of("documentId", existing.getDocumentId(), "versionNo", existing.getVersionNo()));
        });
        String key = stored(workspaceId, personId, file, file.getSize(), format);
        return new StagedDocumentFile(fileName, format, file.getSize(), sha256, key);
    }

    private StagedDocumentFile stageGenerated(UUID workspaceId, UUID personId, String fileName, byte[] content) {
        String safeName = FileNameSanitizer.sanitize(fileName, FALLBACK_FILE_NAME);
        DocumentFormat format = DocumentFormat.detect(safeName, Arrays.copyOf(content,
                        Math.min(content.length, DocumentFormat.HEADER_LENGTH)))
                .orElseThrow(() -> new IllegalStateException("a generated document matched no accepted format"));
        String sha256 = HexFormat.of().formatHex(sha256Digest().digest(content));
        String key = stored(workspaceId, personId, new ByteArrayResource(content), content.length, format);
        return new StagedDocumentFile(safeName, format, content.length, sha256, key);
    }

    /** Under a key of its own in the person's folder, uploaded or generated alike. */
    private String stored(UUID workspaceId, UUID personId, InputStreamSource source, long size,
                          DocumentFormat format) {
        String key = "ws/" + workspaceId + "/people/" + personId + "/documents/" + UUID.randomUUID();
        try (InputStream content = source.getInputStream()) {
            store.put(key, content, size, format.contentType());
        } catch (IOException failure) {
            throw new UncheckedIOException("could not store a person document", failure);
        }
        return key;
    }

    /** An object left behind costs storage, never correctness: no row points at it any more. */
    private void deleteQuietly(String key) {
        try {
            store.delete(key);
        } catch (IOException | RuntimeException failure) {
            log.warn("Could not delete stored document {}; it is unreferenced and safe to sweep", key, failure);
        }
    }

    private PersonDocumentResponse cardOf(UUID userId, UUID workspaceId, PersonDocument document) {
        List<PersonDocumentVersion> stack = versions.findByDocumentIdOrderByVersionNoDesc(document.getId());
        return toDto(document, stack, usersOf(List.of(document), stack), userId, mayRemoveAny(userId, workspaceId));
    }

    private boolean mayRemoveAny(UUID userId, UUID workspaceId) {
        return workspaceAccess.holdsAction(userId, workspaceId, WorkspaceAction.WORKSPACE_MANAGE);
    }

    private Map<UUID, User> usersOf(List<PersonDocument> found, List<PersonDocumentVersion> files) {
        List<UUID> ids = Stream.concat(found.stream().map(PersonDocument::getCreatedBy),
                        files.stream().map(PersonDocumentVersion::getUploadedBy))
                .filter(Objects::nonNull).distinct().toList();
        return users.findAllById(ids).stream().collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private PersonDocumentResponse toDto(PersonDocument document, List<PersonDocumentVersion> stack,
                                         Map<UUID, User> named, UUID userId, boolean mayRemoveAny) {
        User filer = named.get(document.getCreatedBy());
        List<PersonDocumentVersionResponse> files = stack.stream().map(version -> {
            User uploader = named.get(version.getUploadedBy());
            return new PersonDocumentVersionResponse(version.getId(), version.getVersionNo(), version.getFileName(),
                    version.getContentType(), version.getSizeBytes(), version.getUploadedBy(),
                    uploader == null ? null : uploader.getFullName(), version.getUploadedAt(),
                    isPreviewable(version.getContentType()), isPdfConvertible(version.getContentType()),
                    mayRemoveAny || version.isUploadedBy(userId));
        }).toList();
        return new PersonDocumentResponse(document.getId(), document.getCategory().value(), document.getTitle(),
                document.isPrimaryCv(), document.getProjectId(), document.getProjectTitle(), document.getCreatedBy(),
                filer == null ? null : filer.getFullName(), document.getCreatedAt(), document.getUpdatedAt(),
                mayRemoveAny || document.isFiledBy(userId), files);
    }

    private static boolean isPreviewable(String contentType) {
        return DocumentFormat.ofContentType(contentType).filter(DocumentFormat::previewable).isPresent();
    }

    private boolean isPdfConvertible(String contentType) {
        return DocumentFormat.ofContentType(contentType).filter(pdfConverter::converts).isPresent();
    }

    /** {@code Board CV.docx} downloads as {@code Board CV.pdf}; a name with no extension gains one. */
    private static String pdfNameOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return (dot > 0 ? fileName.substring(0, dot) : fileName) + ".pdf";
    }

    private static Instant latestUploadOf(PersonDocumentResponse card) {
        return card.versions().isEmpty() ? Instant.EPOCH : card.versions().getFirst().uploadedAt();
    }

    private static MessageDigest sha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("every JVM ships SHA-256", impossible);
        }
    }
}
