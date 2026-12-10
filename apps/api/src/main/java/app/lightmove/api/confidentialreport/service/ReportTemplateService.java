package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.dto.ReportTemplateChangeRequest;
import app.lightmove.api.confidentialreport.dto.ReportTemplateResponse;
import app.lightmove.api.confidentialreport.dto.ReportTemplateSummaryResponse;
import app.lightmove.api.confidentialreport.dto.TemplateReadAgainRequest;
import app.lightmove.api.confidentialreport.dto.TemplateVersionRequest;
import app.lightmove.api.confidentialreport.model.CleanedTemplate;
import app.lightmove.api.confidentialreport.model.ReportFile;
import app.lightmove.api.confidentialreport.model.ReportTemplate;
import app.lightmove.api.confidentialreport.model.ReportTemplateChoice;
import app.lightmove.api.confidentialreport.model.ReportTemplateQueued;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplateOutline;
import app.lightmove.api.confidentialreport.repository.ReportTemplateRepository;
import app.lightmove.api.confidentialreport.repository.ReportTemplateVersionRepository;
import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.ratelimit.service.LlmBudget;
import app.lightmove.api.core.ratelimit.service.LlmBudgetGuard;
import app.lightmove.api.core.text.service.SuppliedText;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
 * A workspace's own report templates: uploaded, read, confirmed, published, made the default, replaced and deleted. A
 * file is written to the bucket before the row naming it, and one no row names any more is deleted after.
 */
@Service
@RequiredArgsConstructor
public class ReportTemplateService {

    static final int MOST_TEMPLATES = 20;
    static final int LONGEST_NAME = 120;
    private static final String WORKSPACE_TARGET = "workspace";

    private final ReportTemplateRepository templates;
    private final ReportTemplateVersionRepository versions;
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
        List<ReportTemplate> all = templates.findByWorkspaceIdOrderByCreatedAt(workspaceId);
        Map<UUID, ReportTemplateVersion> current = versions.findByIdInAndWorkspaceId(all.stream()
                        .map(ReportTemplate::getCurrentVersionId).filter(Objects::nonNull).toList(), workspaceId)
                .stream().collect(Collectors.toMap(ReportTemplateVersion::getId, Function.identity()));
        return all.stream()
                .map(template -> ReportTemplateViews.summaryOf(template, current.get(template.getCurrentVersionId()),
                        template.getId().equals(defaultId)))
                .toList();
    }

    @Transactional(readOnly = true)
    public ReportTemplateResponse get(UUID workspaceId, UUID templateId) {
        ReportTemplate template = templateOf(workspaceId, templateId);
        return responseOf(template, currentOf(template));
    }

    /** A file carrying its own tags is read at once; any other waits for the worker, spending the budget once now. */
    public ReportTemplateResponse upload(UUID userId, UUID workspaceId, MultipartFile file, @Nullable String name,
                                         HttpServletRequest httpRequest) {
        String given = SuppliedText.blankToNull(name);
        if (given != null && given.length() > LONGEST_NAME) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "name",
                    "Keep the name to " + LONGEST_NAME + " characters");
        }
        Received received = received(file);
        if (templates.countByWorkspaceId(workspaceId) >= MOST_TEMPLATES) {
            throw ApiException.withProperty(ErrorCode.REPORT_TEMPLATE_LIMIT, "most", MOST_TEMPLATES);
        }
        spendBudget(received, userId);
        ReportTemplateResponse uploaded = kept(workspaceId, received, key -> {
            ReportTemplate template = templates.saveAndFlush(ReportTemplate.uploaded(workspaceId,
                    given == null ? nameOf(received.cleaned().fileName()) : given, userId));
            ReportTemplateVersion version = versionOf(template, 1, received, key, userId);
            template.currentVersion(version.getId());
            templates.saveAndFlush(template);
            return responseOf(template, version);
        });
        audited(WorkspaceEventType.REPORT_TEMPLATE_CHANGED, userId, workspaceId, httpRequest)
                .detail("kind", "uploaded")
                .detail("templateId", uploaded.id().toString())
                .detail("taggedByHand", Boolean.toString(received.byHand() != null))
                .record();
        return uploaded;
    }

    /** A new file is a new version and a new draft: read again, confirmed again, published again. */
    public ReportTemplateResponse replaceFile(UUID userId, UUID workspaceId, UUID templateId, MultipartFile file,
                                              HttpServletRequest httpRequest) {
        templateOf(workspaceId, templateId);
        Received received = received(file);
        spendBudget(received, userId);
        ReportTemplateResponse replaced = kept(workspaceId, received, key -> {
            ReportTemplate template = templates.findLockedByIdAndWorkspaceId(templateId, workspaceId)
                    .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
            ReportTemplateVersion version = versionOf(template,
                    versions.latestVersionNoOf(templateId, workspaceId) + 1, received, key, userId);
            backToDraft(template, version);
            return responseOf(template, version);
        });
        audited(WorkspaceEventType.REPORT_TEMPLATE_CHANGED, userId, workspaceId, httpRequest)
                .detail("kind", "replaced")
                .detail("templateId", templateId.toString())
                .record();
        return replaced;
    }

    /** Read again with the admin's hint; what they confirmed of the last reading is kept where it still fits. */
    @Transactional
    public ReportTemplateResponse readAgain(UUID userId, UUID workspaceId, UUID templateId,
                                            TemplateReadAgainRequest request) {
        ReportTemplate template = templates.findLockedByIdAndWorkspaceId(templateId, workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        ReportTemplateVersion version = lockedCurrent(template, request.version());
        if (version.isTaggedByHand()) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_TAGGED_BY_HAND);
        }
        if (version.isBeingRead()) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_BEING_READ);
        }
        llmBudget.require(LlmBudget.REPORT_TEMPLATE, userId);
        version.readAgain(SuppliedText.blankToNull(request.hint()), userId);
        versions.saveAndFlush(version);
        backToDraft(template, version);
        events.publishEvent(new ReportTemplateQueued(version.getId()));
        return responseOf(template, version);
    }

    @Transactional
    public ReportTemplateResponse change(UUID userId, UUID workspaceId, UUID templateId,
                                         ReportTemplateChangeRequest request, HttpServletRequest httpRequest) {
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
            template.attachByDefault(ReportSettingsService.categoriesOf(request.defaultAttachments()));
        }
        templates.saveAndFlush(template);
        audited(WorkspaceEventType.REPORT_TEMPLATE_CHANGED, userId, workspaceId, httpRequest)
                .detail("kind", "details-changed")
                .detail("templateId", templateId.toString())
                .detail("renamed", Boolean.toString(request.name() != null))
                .detail("language", Boolean.toString(request.language() != null))
                .detail("defaultAttachments", Boolean.toString(request.defaultAttachments() != null))
                .record();
        return responseOf(template, currentOf(template));
    }

    /** Only a template read, with nothing left to confirm, is published: researchers can then pick it. */
    @Transactional
    public ReportTemplateResponse publish(UUID userId, UUID workspaceId, UUID templateId,
                                          TemplateVersionRequest request, HttpServletRequest httpRequest) {
        ReportTemplate template = templates.findLockedByIdAndWorkspaceId(templateId, workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        ReportTemplateVersion version = lockedCurrent(template, request.version());
        if (version.isBeingRead()) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_BEING_READ);
        }
        TemplateMapping mapping = version.getMapping();
        if (!version.isRead() || version.getTaggedStorageKey() == null || mapping == null
                || mapping.unconfirmed() > 0) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_NOT_READY);
        }
        template.publish();
        templates.saveAndFlush(template);
        audited(WorkspaceEventType.REPORT_TEMPLATE_CHANGED, userId, workspaceId, httpRequest)
                .detail("kind", "published")
                .detail("templateId", templateId.toString())
                .record();
        return responseOf(template, version);
    }

    /** The template new reports start in: a published one, or Standard where {@code templateId} is null. */
    @Transactional
    public void makeDefault(UUID userId, UUID workspaceId, @Nullable UUID templateId,
                            HttpServletRequest httpRequest) {
        if (templateId != null && !templates.findLockedByIdAndWorkspaceId(templateId, workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND)).isReady()) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_NOT_PUBLISHED);
        }
        settings.startIn(workspaceId, templateId);
        audited(WorkspaceEventType.REPORT_TEMPLATE_DEFAULT_SET, userId, workspaceId, httpRequest)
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
        audited(WorkspaceEventType.REPORT_TEMPLATE_CHANGED, userId, workspaceId, httpRequest)
                .detail("kind", "deleted")
                .detail("templateId", templateId.toString())
                .record();
    }

    /** The tagged copy, to change in Word and upload back: its tags are then used as they are. */
    public ReportFile tagged(UUID workspaceId, UUID templateId) {
        ReportTemplate template = templateOf(workspaceId, templateId);
        ReportTemplateVersion version = taggedOf(currentOf(template));
        return new ReportFile(template.getName() + " (tagged).docx", files.read(version.getTaggedStorageKey()));
    }

    /** The current version of a published template, for a report started in it. */
    ReportTemplateChoice publishedChoiceOf(UUID workspaceId, UUID templateId) {
        ReportTemplate template = templates.findLockedByIdAndWorkspaceId(templateId, workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        ReportTemplateVersion version = currentOf(template);
        if (!template.isReady() || !version.isRead()) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_TEMPLATE_UNAVAILABLE);
        }
        return ReportTemplateChoice.uploaded(version.getId());
    }

    /** The template a report starts in when none is named: the default while it is published, else Standard. */
    ReportTemplateChoice defaultChoiceOf(UUID workspaceId) {
        UUID defaultId = settings.settingsOf(workspaceId).getDefaultTemplateId();
        if (defaultId == null) {
            return ReportTemplateChoice.STANDARD;
        }
        return templates.findByIdAndWorkspaceId(defaultId, workspaceId)
                .filter(ReportTemplate::isReady)
                .flatMap(template -> versions.findByIdAndWorkspaceId(template.getCurrentVersionId(), workspaceId))
                .filter(ReportTemplateVersion::isRead)
                .map(version -> ReportTemplateChoice.uploaded(version.getId()))
                .orElse(ReportTemplateChoice.STANDARD);
    }

    /** A pinned version's template and its name, for a report written in it; empty once the template is deleted. */
    Optional<ReportTemplate> templateOfVersion(UUID workspaceId, @Nullable UUID versionId) {
        return Optional.ofNullable(versionId)
                .flatMap(id -> versions.findByIdAndWorkspaceId(id, workspaceId))
                .flatMap(version -> templates.findByIdAndWorkspaceId(version.getTemplateId(), workspaceId));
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

    /** A version with a tagged copy to draw: refused while it is read, or where its reading failed. */
    static ReportTemplateVersion taggedOf(ReportTemplateVersion version) {
        if (version.isBeingRead()) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_BEING_READ);
        }
        if (version.getTaggedStorageKey() == null || version.getMapping() == null) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_NOT_READY);
        }
        return version;
    }

    ReportTemplateResponse responseOf(ReportTemplate template, ReportTemplateVersion version) {
        UUID defaultId = settings.settingsOf(template.getWorkspaceId()).getDefaultTemplateId();
        return ReportTemplateViews.of(template, version, template.getId().equals(defaultId));
    }

    /** A review page change to a template's reading, after it is kept. */
    void recordChange(UUID userId, UUID workspaceId, UUID templateId, String kind, Map<String, String> details,
                      boolean unpublished, HttpServletRequest httpRequest) {
        AuditService.Builder event = audited(WorkspaceEventType.REPORT_TEMPLATE_CHANGED, userId, workspaceId,
                httpRequest)
                .detail("kind", kind)
                .detail("templateId", templateId.toString())
                .detail("unpublished", Boolean.toString(unpublished));
        details.forEach(event::detail);
        event.record();
    }

    /** A new file or a new reading is a draft again; the default, if it was, goes back to Standard. */
    void backToDraft(ReportTemplate template, ReportTemplateVersion version) {
        template.currentVersion(version.getId());
        templates.saveAndFlush(template);
        if (template.getId().equals(settings.settingsOf(template.getWorkspaceId()).getDefaultTemplateId())) {
            settings.startIn(template.getWorkspaceId(), null);
        }
    }

    private ReportTemplateVersion lockedCurrent(ReportTemplate template, long readVersion) {
        ReportTemplateVersion version = versions.findLockedByIdAndWorkspaceId(template.getCurrentVersionId(),
                        template.getWorkspaceId())
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (version.changeToken() != readVersion) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_STALE);
        }
        return version;
    }

    private Received received(MultipartFile file) {
        CleanedTemplate cleaned = files.cleaned(file);
        DocxOutline outline = ReportTemplateFiles.outlineOf(cleaned.content());
        TemplateMapping byHand = TaggedTemplateReader.isTagged(outline) ? taggedReader.read(cleaned.content()) : null;
        return new Received(cleaned, outline, byHand);
    }

    private void spendBudget(Received received, UUID userId) {
        if (received.byHand() == null) {
            llmBudget.require(LlmBudget.REPORT_TEMPLATE, userId);
        }
    }

    /** The file kept, then the rows naming it written; the file goes again where the rows are not. */
    private ReportTemplateResponse kept(UUID workspaceId, Received received,
                                        Function<String, ReportTemplateResponse> rows) {
        String key = files.keep(workspaceId, "original", received.cleaned().content());
        try {
            return transactions.execute(status -> rows.apply(key));
        } catch (RuntimeException failure) {
            files.deleteQuietly(key);
            throw failure;
        }
    }

    private ReportTemplateVersion versionOf(ReportTemplate template, int versionNo, Received received, String key,
                                            UUID userId) {
        ReportTemplateVersion version = ReportTemplateVersion.uploaded(template, versionNo,
                received.cleaned().fileName(), received.cleaned().content().length, received.cleaned().sha256(), key,
                TemplateOutline.of(received.outline().paragraphs()), received.cleaned().fontWarnings(), userId);
        if (received.byHand() != null) {
            version.readByHand(received.byHand());
        }
        version = versions.saveAndFlush(version);
        if (received.byHand() == null) {
            events.publishEvent(new ReportTemplateQueued(version.getId()));
        }
        return version;
    }

    private AuditService.Builder audited(WorkspaceEventType type, UUID userId, UUID workspaceId,
                                      HttpServletRequest httpRequest) {
        return audit.event(type).actor(userId).workspace(workspaceId).target(WORKSPACE_TARGET, workspaceId)
                .from(httpRequest);
    }

    private static String nameOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String stem = (dot > 0 ? fileName.substring(0, dot) : fileName).replace('_', ' ').strip();
        String named = stem.isEmpty() ? "Report template" : stem;
        return named.length() > LONGEST_NAME ? named.substring(0, LONGEST_NAME).strip() : named;
    }

    /** An upload cleaned and outlined, and its reading where it carries its own tags. */
    private record Received(CleanedTemplate cleaned, DocxOutline outline, @Nullable TemplateMapping byHand) {}
}
