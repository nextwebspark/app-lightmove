package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.PersonDocumentUploadResponse;
import app.lightmove.api.candidate.service.CandidateScorecardService;
import app.lightmove.api.candidate.service.PersonDocumentService;
import app.lightmove.api.candidate.service.PersonRecordService;
import app.lightmove.api.confidentialreport.constant.ReportTemplateKind;
import app.lightmove.api.confidentialreport.model.CandidateConfidentialReport;
import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.ReportBranding;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportPosition;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.repository.ReportTemplateVersionRepository;
import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.model.TemplateSyntaxException;
import app.lightmove.api.core.docx.service.DocxTemplateRenderer;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.core.storage.model.EncodedImage;
import app.lightmove.api.core.storage.service.EmailImageEncoder;
import app.lightmove.api.project.dto.ProjectResponse;
import app.lightmove.api.project.service.ProjectService;
import app.lightmove.api.workspace.service.FirmService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * A draft drawn into its template, Standard or the firm's own pinned version, with the package and scores as they are
 * now: filed in Documents, or for a preview.
 */
@Component
@RequiredArgsConstructor
class ConfidentialReportFiler {

    static final String TITLE = "Confidential report";

    /** {@code app_lm_person_document.title}'s width. */
    private static final int LONGEST_DOCUMENT_TITLE = 255;

    /** Short enough that the sanitiser's 255 never cuts the extension the format is detected by. */
    private static final int LONGEST_FILE_STEM = 200;

    private final CandidateScorecardService scorecards;
    private final PersonRecordService records;
    private final PersonDocumentService documents;
    private final ProjectService projects;
    private final FirmService firms;
    private final UserRepository users;
    private final ReportBrandingReader branding;
    private final StandardReportRenderer renderer;
    private final DocxTemplateRenderer templateRenderer;
    private final ReportTemplateVersionRepository templateVersions;
    private final ReportTemplateFiles templateFiles;
    private final Clock clock;

    PersonDocumentUploadResponse file(UUID userId, CandidateConfidentialReport kept, CandidateResponse candidate,
                                      HttpServletRequest httpRequest) {
        ConfidentialReport content = contentOf(userId, kept, kept.getDraft(), candidate);
        return documents.fileGenerated(userId, kept.getWorkspaceId(), kept.getPersonId(), kept.getProjectId(),
                kept.getPersonDocumentId(), documentTitleOf(content.position().title()),
                fileNameOf(content.candidateName()), rendered(kept, content),
                PersonDocumentCategory.CONFIDENTIAL_REPORT, httpRequest);
    }

    /** {@code draft} drawn as Create would draw it, prepared by {@code userId}, and filed nowhere. */
    byte[] docxOf(UUID userId, CandidateConfidentialReport report, ReportDraft draft, CandidateResponse candidate) {
        return rendered(report, contentOf(userId, report, draft, candidate));
    }

    private ConfidentialReport contentOf(UUID userId, CandidateConfidentialReport report, ReportDraft draft,
                                         CandidateResponse candidate) {
        UUID workspaceId = report.getWorkspaceId();
        UUID projectId = report.getProjectId();
        return ReportAssembler.assemble(LocalDate.now(clock), draft, positionOf(workspaceId, projectId),
                consultantOf(userId), candidate.compensation(), scorecards.read(workspaceId, projectId,
                        candidate.id()), photoOf(workspaceId, report.getPersonId()));
    }

    /** The photo on the person's record now, as print draws it; one this JDK cannot read is left out. */
    private @Nullable EncodedImage photoOf(UUID workspaceId, UUID personId) {
        return records.storedPhotoOf(workspaceId, personId)
                .flatMap(photo -> EmailImageEncoder.reportPhoto(photo.content()))
                .orElse(null);
    }

    /**
     * {@code draft} laid over the parts its pinned template asks for now, which an admin may have changed since it was
     * written; refused while that template is being read again. Standard, or a template gone, takes it as it is.
     */
    ReportDraft placedFor(CandidateConfidentialReport report, ReportDraft draft) {
        if (report.getTemplate() != ReportTemplateKind.UPLOADED) {
            return draft;
        }
        Optional<ReportTemplateVersion> pinned = Optional.ofNullable(report.getTemplateVersionId())
                .flatMap(id -> templateVersions.findByIdAndWorkspaceId(id, report.getWorkspaceId()));
        if (pinned.isPresent() && pinned.get().isBeingRead()) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_BEING_READ);
        }
        return pinned.filter(version -> version.getMapping() != null && version.getOutline() != null)
                .map(version -> TemplateWrittenParts.storedOf(TemplateWrittenParts.placesOf(version.getMapping(),
                        version.getOutline())))
                .filter(places -> !places.equals(draft.places()))
                .map(places -> TemplateWrittenParts.placed(draft, places))
                .orElse(draft);
    }

    private byte[] rendered(CandidateConfidentialReport report, ConfidentialReport content) {
        ReportBranding brand = branding.brandingOf(report.getWorkspaceId());
        if (report.getTemplate() != ReportTemplateKind.UPLOADED) {
            return renderer.render(content, brand);
        }
        ReportTemplateVersion version = Optional.ofNullable(report.getTemplateVersionId())
                .flatMap(id -> templateVersions.findByIdAndWorkspaceId(id, report.getWorkspaceId()))
                .filter(found -> found.getMapping() != null && found.getTaggedStorageKey() != null)
                .orElseThrow(() -> ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_TEMPLATE_GONE));
        TemplateMapping mapping = version.getMapping();
        TemplateFields fields = mapping.standardTags() ? StandardReportFields.of(content, brand)
                : TemplateReportFields.of(mapping, content, brand);
        try {
            return templateRenderer.render(templateFiles.read(version.getTaggedStorageKey()), fields,
                    StandardReportRenderer.propertiesOf(content, brand)).content();
        } catch (TemplateSyntaxException | IllegalArgumentException broken) {
            throw new ApiException(ErrorCode.CONFIDENTIAL_REPORT_TEMPLATE_BROKEN, broken.getMessage());
        }
    }

    static String documentTitleOf(String positionTitle) {
        String title = TITLE + " · " + positionTitle;
        return title.length() > LONGEST_DOCUMENT_TITLE ? title.substring(0, LONGEST_DOCUMENT_TITLE).strip() : title;
    }

    /** "Fatima_Al_Mazrouei_Confidential_report.docx", as the mockup names it. */
    static String fileNameOf(String candidateName) {
        return stemOf(candidateName) + ".docx";
    }

    static String previewFileNameOf(String candidateName) {
        return stemOf(candidateName) + "_preview.pdf";
    }

    private static String stemOf(String candidateName) {
        String stem = candidateName.strip().replaceAll("\\s+", "_");
        return (stem.length() > LONGEST_FILE_STEM ? stem.substring(0, LONGEST_FILE_STEM) : stem)
                + "_Confidential_report";
    }

    private ReportPosition positionOf(UUID workspaceId, UUID projectId) {
        ProjectResponse project = projects.get(workspaceId, projectId, ProjectAudience.STAFF);
        return new ReportPosition(project.positionTitle(),
                ReportWording.clientLabel(firms.brandOf(workspaceId).mode()), project.clientName());
    }

    private ReportConsultant consultantOf(UUID userId) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        return ReportConsultant.of(user);
    }
}
