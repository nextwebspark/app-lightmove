package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.billing.usage.constant.UsageKind;
import app.lightmove.api.billing.usage.service.FairUseGuard;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.PersonDocumentUploadResponse;
import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.candidate.service.PersonDocumentService;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.ReportStatus;
import app.lightmove.api.confidentialreport.constant.ReportTemplateKind;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportDraftRequest;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportResponse;
import app.lightmove.api.confidentialreport.dto.StartConfidentialReportRequest;
import app.lightmove.api.confidentialreport.model.CandidateConfidentialReport;
import app.lightmove.api.confidentialreport.model.ConfidentialReportQueued;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.repository.CandidateConfidentialReportRepository;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.ratelimit.service.LlmBudget;
import app.lightmove.api.core.ratelimit.service.LlmBudgetGuard;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.workspace.service.WorkspaceAiControlsReader;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A candidate's confidential report for one position, from the Assessment tab: start, keep, create and discard, all
 * the position's staff's ({@code WORK_EXECUTE}). A restricted person is refused at start and at Create.
 */
@Service
@RequiredArgsConstructor
public class ConfidentialReportService {

    private final CandidateConfidentialReportRepository reports;
    private final CandidateService candidates;
    private final PersonDocumentService documents;
    private final ConfidentialReportFiler filer;
    private final WorkspaceAiControlsReader aiControls;
    private final LlmBudgetGuard llmBudget;
    private final FairUseGuard fairUse;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactions;

    @Transactional(readOnly = true)
    public ConfidentialReportResponse read(UUID workspaceId, UUID projectId, UUID candidateId) {
        UUID personId = personOf(workspaceId, projectId, candidateId);
        return reports.findByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, personId)
                .map(ConfidentialReportResponse::of)
                .orElseGet(ConfidentialReportResponse::none);
    }

    /** A report created before stays the document the next Create adds a version to. */
    @Transactional
    public ConfidentialReportResponse start(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                                            StartConfidentialReportRequest request, HttpServletRequest httpRequest) {
        CandidateResponse candidate = candidates.get(workspaceId, projectId, candidateId, ProjectAudience.STAFF);
        refuseIfRestricted(workspaceId, projectId, candidateId);
        ReportTemplateKind template = ApiValueEnum.parse(ReportTemplateKind.class, request.template(),
                ReportTemplateKind.STANDARD, "report template");
        UUID cvVersionId = request.cvVersionId();
        if (cvVersionId != null
                && documents.attachableVersionOf(workspaceId, candidate.personId(), cvVersionId).isEmpty()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "cvVersionId", "That CV is no longer on file");
        }
        Optional<CandidateConfidentialReport> existing = reports
                .findByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, candidate.personId());
        if (existing.isPresent() && existing.get().isInProgress()) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_IN_PROGRESS);
        }
        boolean aiAllowed = aiControls.aiControlsOf(workspaceId).draftAssessments();
        if (aiAllowed) {
            llmBudget.require(LlmBudget.CONFIDENTIAL_REPORT, userId);
            fairUse.check(workspaceId, userId, UsageKind.AI_ENRICH, 1);
        }
        CandidateConfidentialReport report = existing
                .map(again -> {
                    again.queueAgain(template, cvVersionId, userId);
                    return again;
                })
                .orElseGet(() -> CandidateConfidentialReport.queued(workspaceId, projectId, candidate.personId(),
                        candidateId, template, cvVersionId, userId));
        try {
            reports.saveAndFlush(report);
        } catch (DataIntegrityViolationException startedTwice) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_IN_PROGRESS);
        }
        events.publishEvent(new ConfidentialReportQueued(report.getId()));
        audit.projectEvent(ProjectEventType.CONFIDENTIAL_REPORT_REQUESTED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidateId.toString())
                .detail("cvSent", Boolean.toString(aiAllowed && cvVersionId != null))
                .detail("aiAllowed", Boolean.toString(aiAllowed))
                .record();
        return ConfidentialReportResponse.of(report);
    }

    /** Keep as draft, against the version the researcher read. */
    @Transactional
    public ConfidentialReportResponse keep(UUID workspaceId, UUID projectId, UUID candidateId,
                                           ConfidentialReportDraftRequest edits) {
        CandidateConfidentialReport report = reviewable(workspaceId, projectId,
                personOf(workspaceId, projectId, candidateId), edits.version());
        report.keep(ReportDraftEdits.apply(report.getDraft(), edits));
        return ConfidentialReportResponse.of(reports.saveAndFlush(report));
    }

    /**
     * The edits are kept even when the draft is not settled, so nothing typed is lost to the refusal. A draft started
     * while the document was being made stays, and the document is still the one the next Create adds to.
     */
    public ConfidentialReportResponse create(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                                             ConfidentialReportDraftRequest edits, HttpServletRequest httpRequest) {
        CandidateResponse candidate = candidates.get(workspaceId, projectId, candidateId, ProjectAudience.STAFF);
        CandidateConfidentialReport kept = transactions.execute(status -> {
            CandidateConfidentialReport report = reviewable(workspaceId, projectId, candidate.personId(),
                    edits.version());
            report.keep(ReportDraftEdits.apply(report.getDraft(), edits));
            return reports.saveAndFlush(report);
        });
        ReportDraft draft = kept.getDraft();
        if (draft.unsettledCount() > 0 || draft.valueOf(DraftFieldKey.CANDIDATE_NAME).isEmpty()) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_NOT_SETTLED);
        }
        refuseIfRestricted(workspaceId, projectId, candidateId);
        PersonDocumentUploadResponse filed = filer.file(userId, kept, candidate, httpRequest);
        UUID documentId = filed.document().id();
        CandidateConfidentialReport current = transactions.execute(status -> {
            CandidateConfidentialReport report = reports.findLockedById(kept.getId())
                    .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
            if (report.getVersion() == kept.getVersion() && !report.isInProgress()) {
                report.created(draft, documentId);
            } else {
                report.filedAs(documentId);
            }
            return reports.saveAndFlush(report);
        });
        audit.projectEvent(ProjectEventType.CONFIDENTIAL_REPORT_CREATED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidateId.toString())
                .detail("documentId", documentId.toString())
                .record();
        return ConfidentialReportResponse.of(current);
    }

    /** A created report is a document on file and stays, however many drafts were started since. */
    @Transactional
    public void discard(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                        HttpServletRequest httpRequest) {
        UUID personId = personOf(workspaceId, projectId, candidateId);
        CandidateConfidentialReport report = reports
                .findByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, personId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (report.wasCreated()) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_ALREADY_CREATED);
        }
        reports.delete(report);
        audit.projectEvent(ProjectEventType.CONFIDENTIAL_REPORT_DISCARDED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidateId.toString())
                .record();
    }

    private CandidateConfidentialReport reviewable(UUID workspaceId, UUID projectId, UUID personId,
                                                   long readVersion) {
        CandidateConfidentialReport report = reports
                .findByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, personId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (report.getStatus() != ReportStatus.REVIEW && report.getStatus() != ReportStatus.CREATED) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_NOT_READY);
        }
        if (report.getVersion() != readVersion) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_STALE);
        }
        return report;
    }

    /** {@code dossierOf} refuses a person whose processing is restricted, for every use of their record. */
    private void refuseIfRestricted(UUID workspaceId, UUID projectId, UUID candidateId) {
        candidates.dossierOf(workspaceId, projectId, candidateId);
    }

    private UUID personOf(UUID workspaceId, UUID projectId, UUID candidateId) {
        return candidates.get(workspaceId, projectId, candidateId, ProjectAudience.STAFF).personId();
    }
}
