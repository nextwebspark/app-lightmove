package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportAccent;
import app.lightmove.api.confidentialreport.dto.ReportPrintLogoResponse;
import app.lightmove.api.confidentialreport.dto.ReportSettingsResponse;
import app.lightmove.api.confidentialreport.dto.UpdateReportSettingsRequest;
import app.lightmove.api.confidentialreport.model.PrintLogoFile;
import app.lightmove.api.confidentialreport.model.ReportSettings;
import app.lightmove.api.confidentialreport.repository.ReportSettingsRepository;
import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import app.lightmove.api.core.storage.model.EncodedImage;
import app.lightmove.api.core.storage.service.DocumentStore;
import app.lightmove.api.core.storage.service.EmailImageEncoder;
import app.lightmove.api.core.text.service.FileNameSanitizer;
import app.lightmove.api.workspace.service.FirmService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Standard's branding, Settings → Confidential report templates: the colours and credit line, and a print logo kept in
 * the documents bucket. The logo's bytes go to the bucket before its row changes, so a row never names a file that is
 * not there; a file the row no longer names is deleted after, and a failed delete leaves only an unreferenced file.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportSettingsService {

    static final long MAX_PRINT_LOGO_BYTES = 2L * 1024 * 1024;

    /** Narrower than this, a logo across the cover blurs in print. */
    static final int PRINT_SHARP_WIDTH_PX = 600;

    private static final String WORKSPACE_TARGET = "workspace";

    private final ReportSettingsRepository settings;
    private final DocumentStore store;
    private final FirmService firms;
    private final PdfConverter pdfConverter;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public ReportSettingsResponse get(UUID workspaceId) {
        return responseOf(workspaceId, settingsOf(workspaceId));
    }

    @Transactional
    public ReportSettingsResponse update(UUID userId, UUID workspaceId, UpdateReportSettingsRequest request,
                                         HttpServletRequest httpRequest) {
        ReportSettings saved = settingsOf(workspaceId);
        String accent = ReportAccent.normalised(request.accentColour());
        saved.brand(accent, request.showCreditLine());
        saved = settings.saveAndFlush(saved);
        audit.event(WorkspaceEventType.REPORT_BRANDING_UPDATED).actor(userId).workspace(workspaceId)
                .target(WORKSPACE_TARGET, workspaceId).from(httpRequest)
                .detail("kind", "colours")
                .detail("accentColour", accent)
                .detail("showCreditLine", Boolean.toString(request.showCreditLine()))
                .record();
        return responseOf(workspaceId, saved);
    }

    public ReportSettingsResponse uploadPrintLogo(UUID userId, UUID workspaceId, MultipartFile file,
                                                  HttpServletRequest httpRequest) {
        if (file.getSize() > MAX_PRINT_LOGO_BYTES) {
            throw ApiException.of(ErrorCode.REPORT_LOGO_TOO_LARGE);
        }
        EncodedImage logo = EmailImageEncoder.printLogo(bytesOf(file))
                .orElseThrow(() -> ApiException.of(ErrorCode.REPORT_LOGO_UNREADABLE));
        String extension = "image/png".equals(logo.contentType()) ? "png" : "jpeg";
        String key = "ws/" + workspaceId + "/report-settings/print-logo-" + UUID.randomUUID() + "." + extension;
        put(key, logo);
        PrintLogoFile kept = new PrintLogoFile(key, logo.contentType(),
                FileNameSanitizer.sanitize(file.getOriginalFilename(), "logo." + extension), logo.width(),
                logo.height());
        ReportSettings saved;
        Optional<String> replaced;
        try {
            ReportSettings current = settingsOf(workspaceId);
            replaced = current.usePrintLogo(kept);
            saved = settings.saveAndFlush(current);
        } catch (RuntimeException failure) {
            deleteQuietly(key);
            throw failure;
        }
        replaced.ifPresent(this::deleteQuietly);
        audit.event(WorkspaceEventType.REPORT_BRANDING_UPDATED).actor(userId).workspace(workspaceId)
                .target(WORKSPACE_TARGET, workspaceId).from(httpRequest)
                .detail("kind", "logoSet")
                .detail("widthPx", Integer.toString(logo.width()))
                .record();
        return responseOf(workspaceId, saved);
    }

    public ReportSettingsResponse removePrintLogo(UUID userId, UUID workspaceId, HttpServletRequest httpRequest) {
        Optional<ReportSettings> existing = settings.findByWorkspaceId(workspaceId);
        if (existing.isEmpty() || existing.get().printLogo().isEmpty()) {
            return get(workspaceId);
        }
        ReportSettings current = existing.get();
        Optional<String> dropped = current.dropPrintLogo();
        ReportSettings saved = settings.saveAndFlush(current);
        dropped.ifPresent(this::deleteQuietly);
        audit.event(WorkspaceEventType.REPORT_BRANDING_UPDATED).actor(userId).workspace(workspaceId)
                .target(WORKSPACE_TARGET, workspaceId).from(httpRequest)
                .detail("kind", "logoRemoved")
                .record();
        return responseOf(workspaceId, saved);
    }

    /** The print logo's bytes as kept, for the page to show; empty where reports use the workspace logo. */
    public Optional<EncodedImage> printLogoOf(UUID workspaceId) {
        return settings.findByWorkspaceId(workspaceId).flatMap(ReportSettings::printLogo).map(this::read);
    }

    /** The settings as saved, or the defaults before the first save: never null, never written by a read. */
    ReportSettings settingsOf(UUID workspaceId) {
        return settings.findByWorkspaceId(workspaceId).orElseGet(() -> ReportSettings.defaultsFor(workspaceId));
    }

    EncodedImage read(PrintLogoFile logo) {
        try (InputStream content = store.open(logo.storageKey())) {
            return new EncodedImage(content.readAllBytes(), logo.contentType(), logo.widthPx(), logo.heightPx());
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read a report's print logo", failure);
        }
    }

    private ReportSettingsResponse responseOf(UUID workspaceId, ReportSettings saved) {
        ReportPrintLogoResponse printLogo = saved.printLogo()
                .map(logo -> new ReportPrintLogoResponse(logo.fileName(), logo.contentType(), logo.widthPx(),
                        logo.heightPx(), logo.widthPx() < PRINT_SHARP_WIDTH_PX))
                .orElse(null);
        String logoUrl = firms.brandOf(workspaceId).logoUrl();
        return new ReportSettingsResponse(saved.getAccentColour(), ReportAccent.DEFAULT, saved.isShowCreditLine(),
                printLogo, logoUrl != null && !logoUrl.isBlank(), pdfConverter.converts(DocumentFormat.DOCX),
                saved.getId() == null ? null : saved.getUpdatedAt());
    }

    private void put(String key, EncodedImage logo) {
        try {
            store.put(key, new ByteArrayInputStream(logo.content()), logo.content().length, logo.contentType());
        } catch (IOException failure) {
            throw new UncheckedIOException("could not keep a report's print logo", failure);
        }
    }

    private static byte[] bytesOf(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read an uploaded logo", failure);
        }
    }

    private void deleteQuietly(String key) {
        try {
            store.delete(key);
        } catch (IOException | RuntimeException failure) {
            log.warn("Could not delete a report print logo {}; it is unreferenced and safe to sweep", key, failure);
        }
    }
}
