package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.billing.usage.constant.UsageKind;
import app.lightmove.api.billing.usage.service.FairUseGuard;
import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.PersonDocumentUploadResponse;
import app.lightmove.api.candidate.service.CandidateScorecardService;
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
import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.ConfidentialReportQueued;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportPosition;
import app.lightmove.api.confidentialreport.repository.CandidateConfidentialReportRepository;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.ratelimit.service.LlmBudget;
import app.lightmove.api.core.ratelimit.service.LlmBudgetGuard;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.project.dto.ProjectResponse;
import app.lightmove.api.project.service.ProjectService;
import app.lightmove.api.workspace.service.FirmService;
import app.lightmove.api.workspace.service.WorkspaceAiControlsReader;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A candidate's confidential report for one position, from the Assessment tab: start a draft (the worker fills it),
 * review and keep it, create it into the person's Documents, or discard it. Every door is the position's staff's
 * ({@code WORK_EXECUTE}); a client seat never reaches one. A person whose processing is restricted is refused at
 * start and at create.
 */
@Service
@RequiredArgsConstructor
public class ConfidentialReportService {

    static final String TITLE = "Confidential report";

    private final CandidateConfidentialReportRepository reports;
    private final CandidateService candidates;
    private final CandidateScorecardService scorecards;
    private final PersonDocumentService documents;
    private final ProjectService projects;
    private final FirmService firms;
    private final UserRepository users;
    private final WorkspaceAiControlsReader aiControls;
    private final ReportBrandingReader branding;
    private final StandardReportRenderer renderer;
    private final LlmBudgetGuard llmBudget;
    private final FairUseGuard fairUse;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactions;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ConfidentialReportResponse read(UUID workspaceId, UUID projectId, UUID candidateId) {
        UUID personId = personOf(workspaceId, projectId, candidateId);
        return reports.findByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, personId)
                .map(ConfidentialReportResponse::of)
                .orElseGet(ConfidentialReportResponse::none);
    }

    /**
     * A new draft from the sources as they are now, replacing any draft not being made; a report created before stays
     * the document the next Create adds a version to. Spends the AI budget only while the workspace lets AI draft.
     */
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
        boolean aiAllowed = aiControls.aiControlsOf(workspaceId).draftAssessments();
        if (aiAllowed) {
            llmBudget.require(LlmBudget.CONFIDENTIAL_REPORT, userId);
            fairUse.check(workspaceId, userId, UsageKind.AI_ENRICH, 1);
        }
        CandidateConfidentialReport report = reports
                .findByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, candidate.personId())
                .map(existing -> {
                    if (existing.isInProgress()) {
                        throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_IN_PROGRESS);
                    }
                    existing.queueAgain(template, cvVersionId, userId);
                    return existing;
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

    /** Keep as draft: the researcher's values, against the version they read. */
    @Transactional
    public ConfidentialReportResponse keep(UUID workspaceId, UUID projectId, UUID candidateId,
                                           ConfidentialReportDraftRequest edits) {
        CandidateConfidentialReport report = reviewable(workspaceId, projectId, candidateId, edits.version());
        report.keep(ReportDraftEdits.apply(report.getDraft(), edits));
        return ConfidentialReportResponse.of(reports.saveAndFlush(report));
    }

    /**
     * The edits kept, then — once every disputed value is picked and the candidate has a name — the report drawn with
     * the package and scores as they are now and filed in the person's Documents. Edits are kept even when the draft
     * is not yet settled, so nothing typed is lost to the refusal.
     */
    public ConfidentialReportResponse create(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                                             ConfidentialReportDraftRequest edits, HttpServletRequest httpRequest) {
        CandidateConfidentialReport kept = transactions.execute(status -> {
            CandidateConfidentialReport report = reviewable(workspaceId, projectId, candidateId, edits.version());
            report.keep(ReportDraftEdits.apply(report.getDraft(), edits));
            return reports.saveAndFlush(report);
        });
        ReportDraft draft = kept.getDraft();
        if (draft.unsettledCount() > 0 || draft.valueOf(DraftFieldKey.CANDIDATE_NAME).isEmpty()) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_NOT_SETTLED);
        }
        CandidateResponse candidate = candidates.get(workspaceId, projectId, candidateId, ProjectAudience.STAFF);
        refuseIfRestricted(workspaceId, projectId, candidateId);
        ConfidentialReport content = ReportAssembler.assemble(LocalDate.now(clock), draft,
                positionOf(workspaceId, projectId), consultantOf(userId), candidate.compensation(),
                scorecards.read(workspaceId, projectId, candidateId));
        byte[] docx = renderer.render(content, branding.brandingOf(workspaceId));
        PersonDocumentUploadResponse filed = documents.fileGenerated(userId, workspaceId, kept.getPersonId(),
                projectId, kept.getPersonDocumentId(), TITLE + " · " + content.position().title(),
                fileNameOf(content.candidateName()), docx, PersonDocumentCategory.CONFIDENTIAL_REPORT, httpRequest);
        CandidateConfidentialReport created = transactions.execute(status -> {
            CandidateConfidentialReport report = reports.findLockedById(kept.getId())
                    .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
            report.created(draft, filed.document().id());
            return reports.saveAndFlush(report);
        });
        audit.projectEvent(ProjectEventType.CONFIDENTIAL_REPORT_CREATED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidateId.toString())
                .detail("documentId", filed.document().id().toString())
                .record();
        return ConfidentialReportResponse.of(created);
    }

    /** A draft thrown away, or a failed one cleared; a created report is a document on file and stays. */
    @Transactional
    public void discard(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                        HttpServletRequest httpRequest) {
        UUID personId = personOf(workspaceId, projectId, candidateId);
        CandidateConfidentialReport report = reports
                .findByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, personId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (report.getStatus() == ReportStatus.CREATED) {
            throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_ALREADY_CREATED);
        }
        reports.delete(report);
        audit.projectEvent(ProjectEventType.CONFIDENTIAL_REPORT_DISCARDED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidateId.toString())
                .record();
    }

    private CandidateConfidentialReport reviewable(UUID workspaceId, UUID projectId, UUID candidateId,
                                                   long readVersion) {
        UUID personId = personOf(workspaceId, projectId, candidateId);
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

    private ReportPosition positionOf(UUID workspaceId, UUID projectId) {
        ProjectResponse project = projects.get(workspaceId, projectId, ProjectAudience.STAFF);
        return new ReportPosition(project.positionTitle(),
                ReportWording.clientLabel(firms.brandOf(workspaceId).mode()), project.clientName());
    }

    private ReportConsultant consultantOf(UUID userId) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        return new ReportConsultant(user.getFullName(), user.getTitle(), user.getEmail(), user.getPhone());
    }

    /** "Fatima_Al_Mazrouei_Confidential_report.docx", as the mockup names it. */
    static String fileNameOf(String candidateName) {
        return candidateName.strip().replaceAll("\\s+", "_") + "_Confidential_report.docx";
    }
}
