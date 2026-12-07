package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.billing.usage.constant.UsageKind;
import app.lightmove.api.billing.usage.service.FairUseGuard;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.PersonDocumentUploadResponse;
import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.candidate.service.PersonDocumentService;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.ReportTemplateKind;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportDraftRequest;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportResponse;
import app.lightmove.api.confidentialreport.dto.StartConfidentialReportRequest;
import app.lightmove.api.confidentialreport.model.CandidateConfidentialReport;
import app.lightmove.api.confidentialreport.model.ConfidentialReportQueued;
import app.lightmove.api.confidentialreport.model.ReportAttachment;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportTemplate;
import app.lightmove.api.confidentialreport.model.ReportTemplateChoice;
import app.lightmove.api.confidentialreport.repository.CandidateConfidentialReportRepository;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.ratelimit.service.LlmBudget;
import app.lightmove.api.core.ratelimit.service.LlmBudgetGuard;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.workspace.service.WorkspaceAiControlsReader;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A candidate's confidential report for one position, from the Assessment tab: start, keep, create and discard, all
 * the position's staff's ({@code WORK_EXECUTE}). A restricted person is refused at start and at Create. Each takes the
 * report's row lock first, so two presses at once are answered one after the other.
 */
@Service
@RequiredArgsConstructor
public class ConfidentialReportService {

    private final CandidateConfidentialReportRepository reports;
    private final CandidateService candidates;
    private final PersonDocumentService documents;
    private final ConfidentialReportFiler filer;
    private final ReportTemplateService reportTemplates;
    private final ReportAttachments attachments;
    private final ConfidentialReportDraftExpiry expiry;
    private final WorkspaceAiControlsReader aiControls;
    private final LlmBudgetGuard llmBudget;
    private final FairUseGuard fairUse;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactions;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public ConfidentialReportResponse read(UUID workspaceId, UUID projectId, UUID candidateId) {
        UUID personId = personOf(workspaceId, projectId, candidateId);
        return reports.findByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, personId)
                .map(this::responseOf)
                .orElseGet(ConfidentialReportResponse::none);
    }

    /**
     * A report created before stays the document the next Create adds a version to. Two first starts at once race to
     * the insert, and the person's unique constraint answers the second as in progress.
     */
    @Transactional
    public ConfidentialReportResponse start(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                                            StartConfidentialReportRequest request, HttpServletRequest httpRequest) {
        CandidateResponse candidate = candidates.get(workspaceId, projectId, candidateId, ProjectAudience.STAFF);
        refuseIfRestricted(workspaceId, projectId, candidateId);
        ReportTemplateChoice template = templateFor(workspaceId, request);
        UUID cvVersionId = request.cvVersionId();
        if (cvVersionId != null
                && documents.attachableCvVersionOf(workspaceId, candidate.personId(), cvVersionId).isEmpty()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "cvVersionId",
                    "That is no longer one of this person's CVs");
        }
        Optional<CandidateConfidentialReport> existing = reports
                .findLockedByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, candidate.personId());
        if (existing.isPresent() && existing.get().isInProgress()) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_IN_PROGRESS);
        }
        existing.ifPresent(report -> refuseUnseenDraft(report, request.version()));
        boolean aiAllowed = aiControls.aiControlsOf(workspaceId).draftAssessments();
        if (aiAllowed) {
            llmBudget.require(LlmBudget.CONFIDENTIAL_REPORT, userId);
            fairUse.check(workspaceId, userId, UsageKind.AI_ENRICH, 1);
        }
        CandidateConfidentialReport report = existing
                .map(again -> {
                    again.queueAgain(template, cvVersionId, userId, aiAllowed);
                    return again;
                })
                .orElseGet(() -> CandidateConfidentialReport.queued(workspaceId, projectId, candidate.personId(),
                        candidateId, template, cvVersionId, userId, aiAllowed));
        reports.saveAndFlush(report);
        events.publishEvent(new ConfidentialReportQueued(report.getId()));
        audit.projectEvent(ProjectEventType.CONFIDENTIAL_REPORT_REQUESTED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidateId.toString())
                .detail("cvSent", Boolean.toString(aiAllowed && cvVersionId != null))
                .detail("aiAllowed", Boolean.toString(aiAllowed))
                .record();
        return responseOf(report);
    }

    /**
     * A new draft replaces the one there, so only a caller who read it may: a stale tab still showing no report, or a
     * created one before a colleague's edits, is refused before any budget is spent. Nothing is lost where no draft is.
     */
    static void refuseUnseenDraft(CandidateConfidentialReport report, @Nullable Long readVersion) {
        if (report.getDraft() != null && (readVersion == null || readVersion != report.getVersion())) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_STALE);
        }
    }

    /** A template named, Standard asked for, or else the workspace's default. */
    private ReportTemplateChoice templateFor(UUID workspaceId, StartConfidentialReportRequest request) {
        if (request.templateId() != null) {
            return reportTemplates.publishedChoiceOf(workspaceId, request.templateId());
        }
        ReportTemplateKind asked = ApiValueEnum.parse(ReportTemplateKind.class, request.template(), null,
                "report template");
        if (asked == ReportTemplateKind.UPLOADED) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "templateId", "Pick a template");
        }
        return asked == ReportTemplateKind.STANDARD ? ReportTemplateChoice.STANDARD
                : reportTemplates.defaultChoiceOf(workspaceId);
    }

    /** Keep as draft, against the version the researcher read. */
    @Transactional
    public ConfidentialReportResponse keep(UUID workspaceId, UUID projectId, UUID candidateId,
                                           ConfidentialReportDraftRequest edits) {
        CandidateConfidentialReport report = reviewable(workspaceId, projectId,
                personOf(workspaceId, projectId, candidateId), edits.version());
        report.keep(edited(report, edits));
        return responseOf(reports.saveAndFlush(report));
    }

    /**
     * The edits are kept even when the draft is not settled, so nothing typed is lost to the refusal. The version moves
     * on before the document is filed, edited or not, so a second Create read at the same version is refused as stale
     * rather than filing a document of its own. An attachment that would not bind is refused before anything is
     * filed. A draft started while the document was being made stays, and the document is still the one the next
     * Create adds to. A draft a colleague discarded meanwhile leaves the document filed and nothing to point at it.
     */
    public ConfidentialReportResponse create(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                                             ConfidentialReportDraftRequest edits, HttpServletRequest httpRequest) {
        CandidateResponse candidate = candidates.get(workspaceId, projectId, candidateId, ProjectAudience.STAFF);
        CandidateConfidentialReport kept = transactions.execute(status -> {
            CandidateConfidentialReport report = reviewable(workspaceId, projectId, candidate.personId(),
                    edits.version());
            entityManager.lock(report, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
            report.keep(edited(report, edits));
            return reports.saveAndFlush(report);
        });
        ReportDraft draft = kept.getDraft();
        ReportDraft placed = filer.placedFor(kept, draft);
        if (!placed.places().equals(draft.places())) {
            transactions.executeWithoutResult(status -> reports.findLockedByIdAndWorkspaceId(kept.getId(), workspaceId)
                    .filter(report -> report.getVersion() == kept.getVersion() && report.isReviewable())
                    .ifPresent(report -> {
                        report.keep(placed);
                        reports.saveAndFlush(report);
                    }));
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_TEMPLATE_CHANGED);
        }
        if (draft.unsettledCount() > 0) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_NOT_SETTLED);
        }
        refuseUnnamed(draft);
        refuseIfRestricted(workspaceId, projectId, candidateId);
        List<ReportAttachment> carried = attachments.pin(workspaceId, candidate.personId(), draft.attachments());
        PersonDocumentUploadResponse filed = filer.file(userId, kept, candidate, httpRequest);
        UUID documentId = filed.document().id();
        Optional<CandidateConfidentialReport> current = transactions.execute(status -> reports
                .findLockedByIdAndWorkspaceId(kept.getId(), workspaceId)
                .map(report -> {
                    if (report.getVersion() == kept.getVersion() && !report.isInProgress()) {
                        report.created(draft, documentId, carried);
                    } else {
                        report.filedAs(documentId, carried);
                    }
                    return reports.saveAndFlush(report);
                }));
        audit.projectEvent(ProjectEventType.CONFIDENTIAL_REPORT_CREATED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidateId.toString())
                .detail("documentId", documentId.toString())
                .detail("attachments", Integer.toString(carried.size()))
                .record();
        return current.map(this::responseOf).orElseGet(ConfidentialReportResponse::none);
    }

    /** A created report is a document on file and stays, however many drafts were started since. */
    @Transactional
    public void discard(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                        HttpServletRequest httpRequest) {
        UUID personId = personOf(workspaceId, projectId, candidateId);
        CandidateConfidentialReport report = reports
                .findLockedByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, personId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (report.wasCreated()) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_ALREADY_CREATED);
        }
        if (report.isInProgress()) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_IN_PROGRESS);
        }
        reports.delete(report);
        audit.projectEvent(ProjectEventType.CONFIDENTIAL_REPORT_DISCARDED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidateId.toString())
                .record();
    }

    /** Attachments sent are held to the person's documents that can be attached, in the order sent. */
    private ReportDraft edited(CandidateConfidentialReport report, ConfidentialReportDraftRequest edits) {
        ReportDraft edited = ReportDraftEdits.apply(report.getDraft(), edits);
        if (edits.attachments() == null) {
            return edited;
        }
        return edited.withAttachments(attachments.attachable(report.getWorkspaceId(), report.getPersonId(),
                edited.attachments()));
    }

    private ConfidentialReportResponse responseOf(CandidateConfidentialReport report) {
        Set<UUID> onFile = attachments.stillOnFile(report.getWorkspaceId(), report.getPersonId(),
                        report.getAttachments()).stream()
                .map(carried -> carried.version().versionId())
                .collect(Collectors.toSet());
        ReportTemplate uploaded = reportTemplates.templateOfVersion(report.getWorkspaceId(),
                report.getTemplateVersionId()).orElse(null);
        return ConfidentialReportResponse.of(report, uploaded, onFile, expiry.expiresAtOf(report));
    }

    private CandidateConfidentialReport reviewable(UUID workspaceId, UUID projectId, UUID personId,
                                                   long readVersion) {
        CandidateConfidentialReport report = reports
                .findLockedByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, personId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        return reviewableAt(report, readVersion);
    }

    /** A draft the panel can act on, at the version it read: never one that is gone, or a colleague's newer one. */
    static CandidateConfidentialReport reviewableAt(CandidateConfidentialReport report, long readVersion) {
        if (!report.isReviewable()) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_NOT_READY);
        }
        if (report.getVersion() != readVersion) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_STALE);
        }
        return report;
    }

    /** Created only with a name, as the report is titled by it. */
    static void refuseUnnamed(ReportDraft draft) {
        if (draft.valueOf(DraftFieldKey.CANDIDATE_NAME).isEmpty()) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_NOT_SETTLED);
        }
    }

    /** {@code dossierOf} refuses a person whose processing is restricted, for every use of their record. */
    private void refuseIfRestricted(UUID workspaceId, UUID projectId, UUID candidateId) {
        candidates.dossierOf(workspaceId, projectId, candidateId);
    }

    private UUID personOf(UUID workspaceId, UUID projectId, UUID candidateId) {
        return candidates.get(workspaceId, projectId, candidateId, ProjectAudience.STAFF).personId();
    }
}
