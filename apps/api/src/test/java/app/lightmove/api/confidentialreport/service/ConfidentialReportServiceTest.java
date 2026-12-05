package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.lightmove.api.billing.usage.service.FairUseGuard;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.PersonDocumentResponse;
import app.lightmove.api.candidate.dto.PersonDocumentUploadResponse;
import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.candidate.service.PersonDocumentService;
import app.lightmove.api.confidentialreport.constant.ReportStatus;
import app.lightmove.api.confidentialreport.model.ReportTemplateChoice;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportDraftRequest;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportResponse;
import app.lightmove.api.confidentialreport.model.CandidateConfidentialReport;
import app.lightmove.api.confidentialreport.model.CvFacts;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportNarrative;
import app.lightmove.api.confidentialreport.model.ReportSources;
import app.lightmove.api.confidentialreport.repository.CandidateConfidentialReportRepository;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.ratelimit.service.LlmBudgetGuard;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.workspace.service.WorkspaceAiControlsReader;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Create's last write when the report changed while its document was being filed. */
class ConfidentialReportServiceTest {

    private static final UUID USER = UUID.randomUUID();
    private static final UUID WORKSPACE = UUID.randomUUID();
    private static final UUID PROJECT = UUID.randomUUID();
    private static final UUID DOCUMENT = UUID.randomUUID();

    private final CandidateConfidentialReportRepository reports = mock(CandidateConfidentialReportRepository.class);
    private final CandidateService candidates = mock(CandidateService.class);
    private final ConfidentialReportFiler filer = mock(ConfidentialReportFiler.class);
    private final ConfidentialReportService service = new ConfidentialReportService(reports, candidates,
            mock(PersonDocumentService.class), filer, mock(ReportTemplateService.class), mock(ReportAttachments.class),
            mock(ConfidentialReportDraftExpiry.class), mock(WorkspaceAiControlsReader.class),
            mock(LlmBudgetGuard.class), mock(FairUseGuard.class), mock(AuditService.class, RETURNS_DEEP_STUBS),
            mock(ApplicationEventPublisher.class), new TransactionTemplate(mock(PlatformTransactionManager.class)),
            mock(EntityManager.class));

    private final ReportSources sources = new ReportSourcesFixture().sources();
    private final CandidateResponse candidate = sources.candidate();
    private final ReportDraft draft = ReportDraftBuilder.build(sources, CvFacts.NONE, ReportNarrative.NONE);
    private final CandidateConfidentialReport read = reportInReview();

    @BeforeEach
    void readAndFile() {
        when(candidates.get(WORKSPACE, PROJECT, candidate.id(), ProjectAudience.STAFF)).thenReturn(candidate);
        when(reports.findLockedByWorkspaceIdAndProjectIdAndPersonId(WORKSPACE, PROJECT, candidate.personId()))
                .thenReturn(Optional.of(read));
        when(reports.saveAndFlush(any())).thenAnswer(saved -> saved.getArgument(0));
        when(filer.placedFor(any(), any())).thenAnswer(call -> call.getArgument(1));
        when(filer.file(eq(USER), any(), eq(candidate), any())).thenReturn(new PersonDocumentUploadResponse("created",
                new PersonDocumentResponse(DOCUMENT, "confidential_report", "Confidential report", false, PROJECT,
                        null, USER, null, null, null, false, List.of())));
    }

    @Test
    @DisplayName("with nothing changed meanwhile, the report is created as the filed document")
    void anUnchangedReportIsCreated() {
        when(reports.findLockedByIdAndWorkspaceId(any(), eq(WORKSPACE))).thenReturn(Optional.of(read));

        ConfidentialReportResponse created = create();

        assertThat(created.status()).isEqualTo("created");
        assertThat(read.getPersonDocumentId()).isEqualTo(DOCUMENT);
    }

    @Test
    @DisplayName("a draft started while the document was filed stays, and the next Create adds to that document")
    void aDraftStartedMeanwhileStays() {
        CandidateConfidentialReport started = reportInReview();
        started.queueAgain(ReportTemplateChoice.STANDARD, null, USER, false);
        when(reports.findLockedByIdAndWorkspaceId(any(), eq(WORKSPACE))).thenReturn(Optional.of(started));

        ConfidentialReportResponse answered = create();

        assertThat(answered.status()).isEqualTo("queued");
        assertThat(started.getStatus()).isEqualTo(ReportStatus.QUEUED);
        assertThat(started.getDraft()).isNull();
        assertThat(started.getPersonDocumentId()).isEqualTo(DOCUMENT);
    }

    @Test
    @DisplayName("a colleague's edits kept meanwhile are not overwritten by the older draft")
    void aColleaguesKeepIsNotOverwritten() {
        CandidateConfidentialReport keptByColleague = reportInReview();
        ReflectionTestUtils.setField(keptByColleague, "version", 1L);
        when(reports.findLockedByIdAndWorkspaceId(any(), eq(WORKSPACE))).thenReturn(Optional.of(keptByColleague));

        create();

        assertThat(keptByColleague.getStatus()).isEqualTo(ReportStatus.REVIEW);
        assertThat(keptByColleague.getPersonDocumentId()).isEqualTo(DOCUMENT);
    }

    @Test
    @DisplayName("a draft a colleague discarded while the document was filed leaves the document, not a 404")
    void aDraftDiscardedMeanwhileLeavesTheDocument() {
        when(reports.findLockedByIdAndWorkspaceId(any(), eq(WORKSPACE))).thenReturn(Optional.empty());

        ConfidentialReportResponse answered = create();

        assertThat(answered.status()).isEqualTo(ConfidentialReportResponse.NONE);
    }

    private ConfidentialReportResponse create() {
        return service.create(USER, WORKSPACE, PROJECT, candidate.id(),
                new ConfidentialReportDraftRequest(0L, null, null, null, null, null), null);
    }

    private CandidateConfidentialReport reportInReview() {
        CandidateConfidentialReport report = CandidateConfidentialReport.queued(WORKSPACE, PROJECT,
                candidate.personId(), candidate.id(), ReportTemplateChoice.STANDARD, null, USER, false);
        report.drafted(draft);
        return report;
    }
}
