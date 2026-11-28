package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.model.AttachableDocument;
import app.lightmove.api.candidate.model.CandidateMaterial;
import app.lightmove.api.candidate.model.NoteOnFile;
import app.lightmove.api.candidate.model.SpokenLine;
import app.lightmove.api.candidate.model.TranscriptOnFile;
import app.lightmove.api.candidate.service.CandidateMaterialService;
import app.lightmove.api.candidate.service.CandidateScorecardService;
import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.candidate.service.PersonDocumentService;
import app.lightmove.api.confidentialreport.constant.ReportFailure;
import app.lightmove.api.confidentialreport.model.ClaimedReport;
import app.lightmove.api.confidentialreport.model.CvText;
import app.lightmove.api.confidentialreport.model.ReportPosition;
import app.lightmove.api.confidentialreport.model.ReportSources;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.core.text.service.ContactRedaction;
import app.lightmove.api.notetaker.service.PendingCallSuggestions;
import app.lightmove.api.position.service.PositionDocumentTextReader;
import app.lightmove.api.project.dto.ProjectResponse;
import app.lightmove.api.project.service.ProjectService;
import app.lightmove.api.workspace.service.FirmService;
import app.lightmove.api.workspace.service.WorkspaceAiControlsReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Reads what a draft is made from, inside the report's workspace scope: the staff read of the record, the position,
 * the chosen CV's text, the assessment, the calls' pending suggestions, and the transcripts and notes
 * the model may quote. Contacts are taken out of every text a prompt sees, and each text is held to its own share. A
 * person whose processing is restricted is refused here, by {@code dossierOf}, as every model run on a person is.
 */
@Component
@RequiredArgsConstructor
class ReportSourceReader {

    static final int MAX_CV_CHARACTERS = 20_000;
    static final int MAX_TRANSCRIPT_CHARACTERS = 12_000;
    static final int MAX_NOTE_CHARACTERS = 6_000;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
            .withZone(ZoneOffset.UTC);

    private final CandidateService candidates;
    private final CandidateScorecardService scorecards;
    private final CandidateMaterialService material;
    private final PersonDocumentService documents;
    private final PositionDocumentTextReader texts;
    private final PendingCallSuggestions callSuggestions;
    private final ProjectService projects;
    private final FirmService firms;
    private final WorkspaceAiControlsReader aiControls;

    ReportSources read(ClaimedReport report) {
        CandidateResponse candidate = candidates.get(report.workspaceId(), report.projectId(), report.candidateId(),
                ProjectAudience.STAFF);
        candidates.dossierOf(report.workspaceId(), report.projectId(), report.candidateId());
        ProjectResponse project = projects.get(report.workspaceId(), report.projectId(), ProjectAudience.STAFF);
        ReportPosition position = new ReportPosition(project.positionTitle(),
                ReportWording.clientLabel(firms.brandOf(report.workspaceId()).mode()), project.clientName());
        CandidateMaterial onFile = material.materialOf(report.projectId(), report.candidateId());
        return new ReportSources(candidate, position, cvOf(report),
                scorecards.read(report.workspaceId(), report.projectId(), report.candidateId()),
                callSuggestions.of(report.workspaceId(), report.projectId(), report.personId()),
                transcriptsOf(material.transcriptsOf(report.projectId(), report.candidateId())),
                notesOf(onFile.notes()),
                aiControls.aiControlsOf(report.workspaceId()).draftAssessments());
    }

    /** The CV chosen when the draft was asked for; a version since removed reads as none. */
    private CvText cvOf(ClaimedReport report) {
        if (report.cvVersionId() == null) {
            return null;
        }
        AttachableDocument version = documents.attachableVersionOf(report.workspaceId(), report.personId(),
                report.cvVersionId()).orElse(null);
        if (version == null) {
            return null;
        }
        try (InputStream content = material.open(version.file())) {
            String text = texts.readUpTo(content.readAllBytes(), MAX_CV_CHARACTERS);
            return new CvText(version.versionId(), version.file().fileName(), ContactRedaction.redact(text));
        } catch (ApiException unreadable) {
            throw new DraftFailedException(ReportFailure.CV_UNREADABLE, "the chosen CV has no text to read");
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read the chosen CV", failure);
        }
    }

    /** Newest call first, each line its time into the call, its speaker and their words; a colleague marked as such. */
    static String transcriptsOf(List<TranscriptOnFile> calls) {
        StringBuilder text = new StringBuilder();
        for (TranscriptOnFile call : calls) {
            StringBuilder block = new StringBuilder("Call of ").append(DAY.format(call.startsAt())).append('\n');
            for (SpokenLine line : call.lines()) {
                block.append(elapsed(call.startsAt(), line.at())).append(' ').append(line.speaker())
                        .append(line.team() ? " (your team)" : "").append(": ").append(line.text()).append('\n');
            }
            if (text.length() + block.length() > MAX_TRANSCRIPT_CHARACTERS) {
                break;
            }
            text.append(block).append('\n');
        }
        return ContactRedaction.redact(text.toString().strip());
    }

    static String notesOf(List<NoteOnFile> notes) {
        String text = notes.stream()
                .filter(note -> note.body() != null && !note.body().isBlank())
                .map(note -> "- " + DAY.format(note.writtenAt()) + ": " + note.body().strip().replace('\n', ' '))
                .collect(Collectors.joining("\n"));
        return ContactRedaction.redact(text.length() > MAX_NOTE_CHARACTERS
                ? text.substring(0, MAX_NOTE_CHARACTERS).strip() : text);
    }

    private static String elapsed(Instant callStart, Instant said) {
        if (callStart == null || said == null) {
            return "--:--";
        }
        long seconds = Math.max(0, Duration.between(callStart, said).getSeconds());
        return "%02d:%02d".formatted(seconds / 60, seconds % 60);
    }
}
