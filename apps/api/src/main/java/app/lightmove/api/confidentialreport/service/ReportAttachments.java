package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.candidate.model.AttachableDocument;
import app.lightmove.api.candidate.model.FiledDocument;
import app.lightmove.api.candidate.service.PersonDocumentService;
import app.lightmove.api.confidentialreport.dto.ReportDraftLimits;
import app.lightmove.api.confidentialreport.model.ReportAttachment;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Which of the person's documents a report's PDF carries after its last page. A new draft ticks the categories report
 * settings name, of CVs only one: the one the draft read, else the first on file. Create pins each document's newest
 * version, refusing first what binding would refuse later. Another report is never attached, nor a file the binder
 * cannot lay out here.
 */
@Component
@RequiredArgsConstructor
class ReportAttachments {

    /** Never carried to a client: another report, and the proof a consent was given (#1474). */
    static final Set<PersonDocumentCategory> NEVER_ATTACHED =
            Set.of(PersonDocumentCategory.CONFIDENTIAL_REPORT, PersonDocumentCategory.CONSENT_EVIDENCE);

    private final PersonDocumentService documents;
    private final ReportSettingsService settings;
    private final PdfConverter converter;
    private final ReportPdfBinder binder;

    List<UUID> defaultsFor(UUID workspaceId, UUID personId, @Nullable UUID cvVersionId) {
        List<FiledDocument> onFile = attachableOf(workspaceId, personId);
        UUID readCv = cvVersionId == null ? null : documents.attachableCvVersionOf(workspaceId, personId, cvVersionId)
                .map(AttachableDocument::documentId).orElse(null);
        Set<UUID> ticked = new LinkedHashSet<>();
        for (PersonDocumentCategory category : settings.settingsOf(workspaceId).attachedByDefault()) {
            List<FiledDocument> filedAs = onFile.stream().filter(document -> document.category() == category)
                    .toList();
            if (category == PersonDocumentCategory.CV) {
                filedAs.stream().filter(cv -> cv.documentId().equals(readCv)).findFirst()
                        .or(() -> filedAs.stream().findFirst())
                        .ifPresent(cv -> ticked.add(cv.documentId()));
            } else {
                filedAs.forEach(document -> ticked.add(document.documentId()));
            }
        }
        return ticked.stream().limit(ReportDraftLimits.MOST_ATTACHMENTS).toList();
    }

    /** Those of {@code documentIds} that can be attached, in their order; one since removed is left out. */
    List<UUID> attachable(UUID workspaceId, UUID personId, List<UUID> documentIds) {
        if (documentIds.isEmpty()) {
            return List.of();
        }
        Set<UUID> onFile = attachableOf(workspaceId, personId).stream().map(FiledDocument::documentId)
                .collect(Collectors.toSet());
        return documentIds.stream().filter(onFile::contains).toList();
    }

    /** Each document's newest version as it is now, opened where that can show it would not bind. */
    List<ReportAttachment> pin(UUID workspaceId, UUID personId, List<UUID> documentIds) {
        if (documentIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, FiledDocument> onFile = attachableOf(workspaceId, personId).stream()
                .collect(Collectors.toMap(FiledDocument::documentId, Function.identity()));
        List<FiledDocument> chosen = documentIds.stream().map(onFile::get).filter(Objects::nonNull).toList();
        long bytes = chosen.stream().mapToLong(document -> document.latest().sizeBytes()).sum();
        if (bytes > ReportPdfBinder.MOST_ATTACHED_BYTES) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_PDF_TOO_LARGE);
        }
        int pages = 0;
        List<ReportAttachment> pinned = new ArrayList<>();
        for (FiledDocument document : chosen) {
            pages += binder.pagesOf(document.documentId(), formatOf(document),
                    () -> documents.open(document.latest()));
            pinned.add(new ReportAttachment(document.documentId(), document.latestVersionId(),
                    document.latest().fileName()));
        }
        if (pages > ReportPdfBinder.MOST_ATTACHED_PAGES) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_PDF_TOO_LARGE);
        }
        return pinned;
    }

    /** The pinned versions still on file, each with its document as it is now: deleted ones are left out. */
    List<CarriedDocument> stillOnFile(UUID workspaceId, UUID personId, List<ReportAttachment> pinned) {
        if (pinned.isEmpty()) {
            return List.of();
        }
        return stillOnFile(workspaceId, personId, documents.filedDocumentsOf(workspaceId, personId), pinned);
    }

    /** As above, against the person's documents already read. */
    List<CarriedDocument> stillOnFile(UUID workspaceId, UUID personId, List<FiledDocument> onFile,
                                      List<ReportAttachment> pinned) {
        if (pinned.isEmpty()) {
            return List.of();
        }
        Map<UUID, FiledDocument> filed = onFile.stream()
                .collect(Collectors.toMap(FiledDocument::documentId, Function.identity()));
        Map<UUID, AttachableDocument> versions = documents.attachableVersionsOf(workspaceId, personId,
                        pinned.stream().map(ReportAttachment::versionId).toList()).stream()
                .collect(Collectors.toMap(AttachableDocument::versionId, Function.identity()));
        List<CarriedDocument> carried = new ArrayList<>();
        for (ReportAttachment attachment : pinned) {
            FiledDocument document = filed.get(attachment.documentId());
            AttachableDocument version = versions.get(attachment.versionId());
            if (document != null && version != null) {
                carried.add(new CarriedDocument(document, version));
            }
        }
        return carried;
    }

    /** A pinned version as it is on file now, with the document it belongs to. */
    record CarriedDocument(FiledDocument document, AttachableDocument version) {

        DocumentFormat format() {
            return DocumentFormat.ofContentType(version.file().contentType()).orElseThrow();
        }
    }

    private List<FiledDocument> attachableOf(UUID workspaceId, UUID personId) {
        return documents.filedDocumentsOf(workspaceId, personId).stream()
                .filter(document -> !NEVER_ATTACHED.contains(document.category()))
                .filter(document -> DocumentFormat.ofContentType(document.latest().contentType())
                        .filter(this::binds).isPresent())
                .toList();
    }

    private boolean binds(DocumentFormat format) {
        return format == DocumentFormat.PDF || format == DocumentFormat.PNG || format == DocumentFormat.JPEG
                || converter.converts(format);
    }

    private static DocumentFormat formatOf(FiledDocument document) {
        return DocumentFormat.ofContentType(document.latest().contentType()).orElseThrow();
    }
}
