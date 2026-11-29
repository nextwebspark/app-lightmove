package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.dto.ReportTemplateChangeRequest;
import app.lightmove.api.confidentialreport.dto.ReportTemplateResponse;
import app.lightmove.api.confidentialreport.dto.ReportTemplateSummaryResponse;
import app.lightmove.api.confidentialreport.dto.TemplateVersionRequest;
import app.lightmove.api.confidentialreport.model.ReportFile;
import app.lightmove.api.confidentialreport.model.ReportSettings;
import app.lightmove.api.confidentialreport.model.ReportTemplate;
import app.lightmove.api.confidentialreport.model.ReportTemplateQueued;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplateOutline;
import app.lightmove.api.confidentialreport.repository.ReportSettingsRepository;
import app.lightmove.api.confidentialreport.repository.ReportTemplateRepository;
import app.lightmove.api.confidentialreport.repository.ReportTemplateVersionRepository;
import app.lightmove.api.confidentialreport.service.ReportTemplateFiles.CleanedTemplate;
import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.ratelimit.service.LlmBudget;
import app.lightmove.api.core.ratelimit.service.LlmBudgetGuard;
import app.lightmove.api.core.text.service.SuppliedText;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * A workspace's own report templates (docs/confidential-reports.md, "Uploaded templates"): uploaded and cleaned, read
 * once by the worker (or at once, where the file carries its own tags), confirmed and published, made the default,
 * replaced, deleted. Reads of the list are any staff member's; everything else an admin's
 * ({@code REPORT_TEMPLATE_MANAGE}). A file is written to the bucket before the row naming it, and one no row names any
 * more is deleted after, so a row never names a missing file.
 */
@Service
@RequiredArgsConstructor
public class ReportTemplateService {

    static final int MOST_TEMPLATES = 20;
    private static final String WORKSPACE_TARGET = "workspace";

    private final ReportTemplateRepository templates;
    private final ReportTemplateVersionRepository versions;
    private final ReportSettingsRepository settingsRows;
    private final ReportSettingsService settings;
    private final ReportTemplateFiles files;
    private final TaggedTemplateReader taggedReader;
    private final LlmBudgetGuard llmBudget;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactions;

    @Transactional(readOnly = true)
    public List<ReportTemplateSummaryResponse> list(UUID workspaceId) {
        UUID defaultId = settings.settingsOf(workspaceId).getDefaultTemplateId();
        Map<UUID, ReportTemplateVersion> current = currentVersionsOf(workspaceId);
        return templates.findByWorkspaceIdOrderByCreatedAt(workspaceId).stream()
                .map(template -> ReportTemplateViews.summaryOf(template, current.get(template.getCurrentVersionId()),
                        template.getId().equals(defaultId)))
                .toList();
    }

    @Transactional(readOnly = true)
    public ReportTemplateResponse get(UUID workspaceId, UUID templateId) {
        ReportTemplate template = templateOf(workspaceId, templateId);
        return responseOf(template, currentOf(template));
    }

    /**
     * A file carrying its own tags is read at once, its tags its own; any other waits for the worker, which spends the
     * template budget once now.
     */
    public ReportTemplateResponse upload(UUID userId, UUID workspaceId, MultipartFile file, @Nullable String name,
                                         HttpServletRequest httpRequest) {
        CleanedTemplate cleaned = files.cleaned(file);
        DocxOutline outline = DocxOutline.of(DocxPackage.read(cleaned.content()));
        TemplateMapping byHand = TaggedTemplateReader.isTagged(outline) ? taggedReader.read(cleaned.content()) : null;
        if (byHand == null) {
            llmBudget.require(LlmBudget.REPORT_TEMPLATE, userId);
        }
        if (templates.countByWorkspaceId(workspaceId) >= MOST_TEMPLATES) {
            throw ApiException.withProperty(ErrorCode.REPORT_TEMPLATE_LIMIT, "most", MOST_TEMPLATES);
        }
        String key = files.keep(workspaceId, "original", cleaned.content());
        ReportTemplateResponse uploaded;
        try {
            uploaded = transactions.execute(status -> {
                ReportTemplate template = templates.saveAndFlush(ReportTemplate.uploaded(workspaceId,
                        nameOf(name, cleaned.fileName()), userId));
                ReportTemplateVersion version = versionOf(template, 1, cleaned, key, outline, byHand, userId);
                template.currentVersion(version.getId());
                templates.saveAndFlush(template);
                return responseOf(template, version);
            });
        } catch (RuntimeException failure) {
            files.deleteQuietly(key);
            throw failure;
        }
        audit.event(WorkspaceEventType.REPORT_TEMPLATE_CHANGED).actor(userId).workspace(workspaceId)
                .target(WORKSPACE_TARGET, workspaceId).from(httpRequest)
                .detail("kind", "uploaded")
                .detail("templateId", uploaded.id().toString())
                .detail("taggedByHand", Boolean.toString(byHand != null))
                .record();
        return uploaded;
    }

    /** A new file is a new version and a new draft: read again, confirmed again, published again. */
    public ReportTemplateResponse replaceFile(UUID userId, UUID workspaceId, UUID templateId, MultipartFile file,
                                              HttpServletRequest httpRequest) {
        templateOf(workspaceId, templateId);
        CleanedTemplate cleaned = files.cleaned(file);
        DocxOutline outline = DocxOutline.of(DocxPackage.read(cleaned.content()));
        TemplateMapping byHand = TaggedTemplateReader.isTagged(outline) ? taggedReader.read(cleaned.content()) : null;
        if (byHand == null) {
            llmBudget.require(LlmBudget.REPORT_TEMPLATE, userId);
        }
        String key = files.keep(workspaceId, "original", cleaned.content());
        ReportTemplateResponse replaced;
        try {
            replaced = transactions.execute(status -> {
                ReportTemplate template = templates.findLockedByIdAndWorkspaceId(templateId, workspaceId)
                        .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
                ReportTemplateVersion version = versionOf(template, versions.latestVersionNoOf(templateId) + 1,
                        cleaned, key, outline, byHand, userId);
                template.currentVersion(version.getId());
                templates.saveAndFlush(template);
                return responseOf(template, version);
            });
        } catch (RuntimeException failure) {
            files.deleteQuietly(key);
            throw failure;
        }
        audit.event(WorkspaceEventType.REPORT_TEMPLATE_CHANGED).actor(userId).workspace(workspaceId)
                .target(WORKSPACE_TARGET, workspaceId).from(httpRequest)
                .detail("kind", "replaced")
                .detail("templateId", templateId.toString())
                .record();
        return replaced;
    }

    /** Read again with the admin's hint; what they confirmed of the last reading is kept where it still fits. */
    @Transactional
    public ReportTemplateResponse readAgain(UUID userId, UUID workspaceId, UUID templateId,
                                            TemplateVersionRequest request) {
        ReportTemplate template = templateOf(workspaceId, templateId);
        ReportTemplateVersion version = lockedCurrent(template, request.version());
        if (version.isTaggedByHand()) {
            throw ApiException.userFacing(ErrorCode.REPORT_TEMPLATE_NOT_READY,
                    "This template carries its own tags: change them in Word and replace the file");
        }
        if (version.isBeingRead()) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_NOT_READY);
        }
        llmBudget.require(LlmBudget.REPORT_TEMPLATE, userId);
        version.readAgain(SuppliedText.blankToNull(request.hint()), userId);
        template.currentVersion(version.getId());
        versions.saveAndFlush(version);
        templates.saveAndFlush(template);
        events.publishEvent(new ReportTemplateQueued(version.getId()));
        return responseOf(template, version);
    }

    @Transactional
    public ReportTemplateResponse change(UUID workspaceId, UUID templateId, ReportTemplateChangeRequest request) {
        ReportTemplate template = templates.findLockedByIdAndWorkspaceId(templateId, workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (request.name() != null) {
            String name = SuppliedText.blankToNull(request.name());
            if (name == null) {
                throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "name", "Give the template a name");
            }
            template.rename(name);
        }
        if (request.language() != null) {
            template.speaks(request.language());
        }
        if (request.defaultAttachments() != null) {
            template.attachByDefault(categoriesOf(request.defaultAttachments()));
        }
        templates.saveAndFlush(template);
        return responseOf(template, currentOf(template));
    }

    /** Only a template read, with nothing left to confirm, is published: researchers can then pick it. */
    @Transactional
    public ReportTemplateResponse publish(UUID userId, UUID workspaceId, UUID templateId,
                                          TemplateVersionRequest request, HttpServletRequest httpRequest) {
        ReportTemplate template = templates.findLockedByIdAndWorkspaceId(templateId, workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        ReportTemplateVersion version = lockedCurrent(template, request.version());
        TemplateMapping mapping = version.getMapping();
        if (version.getTaggedStorageKey() == null || mapping == null || mapping.unconfirmed() > 0) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_NOT_READY);
        }
        template.publish();
        templates.saveAndFlush(template);
        audit.event(WorkspaceEventType.REPORT_TEMPLATE_CHANGED).actor(userId).workspace(workspaceId)
                .target(WORKSPACE_TARGET, workspaceId).from(httpRequest)
                .detail("kind", "published")
                .detail("templateId", templateId.toString())
                .record();
        return responseOf(template, version);
    }

    /** The template new reports start in: a published one, or Standard where {@code templateId} is null. */
    @Transactional
    public void makeDefault(UUID userId, UUID workspaceId, @Nullable UUID templateId,
                            HttpServletRequest httpRequest) {
        if (templateId != null && !templateOf(workspaceId, templateId).isReady()) {
            throw ApiException.userFacing(ErrorCode.REPORT_TEMPLATE_NOT_READY,
                    "Publish this template before making it the default");
        }
        ReportSettings saved = settings.settingsOf(workspaceId);
        saved.startIn(templateId);
        settingsRows.saveAndFlush(saved);
        audit.event(WorkspaceEventType.REPORT_TEMPLATE_DEFAULT_SET).actor(userId).workspace(workspaceId)
                .target(WORKSPACE_TARGET, workspaceId).from(httpRequest)
                .detail("templateId", templateId == null ? "standard" : templateId.toString())
                .record();
    }

    /** Reports already created in it stay in each candidate's Documents; new ones go back to Standard. */
    public void delete(UUID userId, UUID workspaceId, UUID templateId, HttpServletRequest httpRequest) {
        Set<String> keys = transactions.execute(status -> {
            ReportTemplate template = templates.findLockedByIdAndWorkspaceId(templateId, workspaceId)
                    .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
            Set<String> held = new HashSet<>();
            for (ReportTemplateVersion version : versions.findByTemplateIdAndWorkspaceId(templateId, workspaceId)) {
                held.add(version.getOriginalStorageKey());
                Optional.ofNullable(version.getTaggedStorageKey()).ifPresent(held::add);
            }
            templates.delete(template);
            templates.flush();
            return held;
        });
        keys.forEach(files::deleteQuietly);
        audit.event(WorkspaceEventType.REPORT_TEMPLATE_CHANGED).actor(userId).workspace(workspaceId)
                .target(WORKSPACE_TARGET, workspaceId).from(httpRequest)
                .detail("kind", "deleted")
                .detail("templateId", templateId.toString())
                .record();
    }

    /** The tagged copy, to change in Word and upload back: its tags are then used as they are. */
    public ReportFile tagged(UUID workspaceId, UUID templateId) {
        ReportTemplate template = templateOf(workspaceId, templateId);
        ReportTemplateVersion version = currentOf(template);
        if (version.getTaggedStorageKey() == null) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_NOT_READY);
        }
        return new ReportFile(template.getName() + " (tagged).docx", files.read(version.getTaggedStorageKey()));
    }

    ReportTemplate templateOf(UUID workspaceId, UUID templateId) {
        return templates.findByIdAndWorkspaceId(templateId, workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    ReportTemplateVersion currentOf(ReportTemplate template) {
        return Optional.ofNullable(template.getCurrentVersionId())
                .flatMap(id -> versions.findByIdAndWorkspaceId(id, template.getWorkspaceId()))
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    ReportTemplateResponse responseOf(ReportTemplate template, ReportTemplateVersion version) {
        UUID defaultId = settings.settingsOf(template.getWorkspaceId()).getDefaultTemplateId();
        TemplateOutline outline = version.getOutline();
        Function<String, Integer> positionOf = outline == null ? id -> 0 : outline::positionOf;
        return ReportTemplateViews.of(template, version, template.getId().equals(defaultId), positionOf);
    }

    private ReportTemplateVersion lockedCurrent(ReportTemplate template, long readVersion) {
        ReportTemplateVersion version = versions.findLockedByIdAndWorkspaceId(template.getCurrentVersionId(),
                        template.getWorkspaceId())
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (version.getVersion() != readVersion) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_STALE);
        }
        return version;
    }

    private ReportTemplateVersion versionOf(ReportTemplate template, int versionNo, CleanedTemplate cleaned,
                                            String key, DocxOutline outline, @Nullable TemplateMapping byHand,
                                            UUID userId) {
        ReportTemplateVersion version = ReportTemplateVersion.uploaded(template, versionNo, cleaned.fileName(),
                cleaned.content().length, cleaned.sha256(), key, TemplateOutline.of(outline.paragraphs()),
                cleaned.fontWarnings(), userId);
        if (byHand != null) {
            version.readByHand(byHand);
        }
        version = versions.saveAndFlush(version);
        if (byHand == null) {
            events.publishEvent(new ReportTemplateQueued(version.getId()));
        }
        return version;
    }

    private Map<UUID, ReportTemplateVersion> currentVersionsOf(UUID workspaceId) {
        List<UUID> ids = new ArrayList<>();
        templates.findByWorkspaceIdOrderByCreatedAt(workspaceId).forEach(template ->
                Optional.ofNullable(template.getCurrentVersionId()).ifPresent(ids::add));
        return versions.findAllById(ids).stream()
                .collect(Collectors.toMap(ReportTemplateVersion::getId, Function.identity()));
    }

    private static String nameOf(@Nullable String name, String fileName) {
        String given = SuppliedText.blankToNull(name);
        if (given != null) {
            return given.length() > 120 ? given.substring(0, 120).strip() : given;
        }
        int dot = fileName.lastIndexOf('.');
        String stem = (dot > 0 ? fileName.substring(0, dot) : fileName).replace('_', ' ').strip();
        String named = stem.isEmpty() ? "Report template" : stem;
        return named.length() > 120 ? named.substring(0, 120).strip() : named;
    }

    private static Set<PersonDocumentCategory> categoriesOf(List<String> tokens) {
        Set<PersonDocumentCategory> categories = EnumSet.noneOf(PersonDocumentCategory.class);
        for (String token : tokens) {
            PersonDocumentCategory category = ApiValueEnum.require(PersonDocumentCategory.class, token,
                    "document category");
            if (category == PersonDocumentCategory.CONFIDENTIAL_REPORT) {
                throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "defaultAttachments",
                        "A report is never attached to another report");
            }
            categories.add(category);
        }
        return categories;
    }
}
