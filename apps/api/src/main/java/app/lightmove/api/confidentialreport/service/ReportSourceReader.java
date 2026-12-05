package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.candidate.model.PersonDemographics;
import app.lightmove.api.candidate.service.PersonBackgroundService;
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
import app.lightmove.api.common.transcript.CallTranscriptText;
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
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * What a draft is made from, read in the report's workspace scope, with contacts taken out of every text a prompt sees
 * before it is cut to its share, so no part of one is left. A restricted person is refused here by
 * {@code dossierOf}, as every model run on a person is.
 */
@Component
@RequiredArgsConstructor
class ReportSourceReader {

    static final int MAX_CV_CHARACTERS = 20_000;
    static final int MAX_TRANSCRIPT_CHARACTERS = 12_000;
    static final int LEAST_TRANSCRIPT_CHARACTERS = 1_000;
    static final int MAX_NOTE_CHARACTERS = 6_000;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
            .withZone(ZoneOffset.UTC);
    private static final Pattern LINE_BREAK = Pattern.compile("\\R");

    private final CandidateService candidates;
    private final PersonBackgroundService backgrounds;
    private final CandidateScorecardService scorecards;
    private final CandidateMaterialService material;
    private final PersonDocumentService documents;
    private final PositionDocumentTextReader texts;
    private final PendingCallSuggestions callSuggestions;
    private final ProjectService projects;
    private final FirmService firms;
    private final WorkspaceAiControlsReader aiControls;

    /** The model is asked only where AI was on when the draft was asked for and still is. */
    ReportSources read(ClaimedReport report) {
        CandidateResponse candidate = candidates.get(report.workspaceId(), report.projectId(), report.candidateId(),
                ProjectAudience.STAFF);
        refuseIfRestricted(report);
        ProjectResponse project = projects.get(report.workspaceId(), report.projectId(), ProjectAudience.STAFF);
        ReportPosition position = new ReportPosition(project.positionTitle(),
                ReportWording.clientLabel(firms.brandOf(report.workspaceId()).mode()), project.clientName());
        CandidateMaterial onFile = material.materialOf(report.projectId(), report.candidateId());
        String citizenship = backgrounds.confirmedOf(report.workspaceId(), report.projectId(),
                        List.of(report.candidateId()))
                .getOrDefault(report.candidateId(), PersonDemographics.NONE).nationality();
        return new ReportSources(candidate, citizenship, position, cvOf(report),
                scorecards.read(report.workspaceId(), report.projectId(), report.candidateId()),
                callSuggestions.of(report.workspaceId(), report.projectId(), report.personId()),
                transcriptsOf(material.transcriptsOf(report.projectId(), report.candidateId())),
                notesOf(onFile.notes()),
                report.aiAllowed() && aiControls.aiControlsOf(report.workspaceId()).draftAssessments());
    }

    void refuseIfRestricted(ClaimedReport report) {
        candidates.dossierOf(report.workspaceId(), report.projectId(), report.candidateId());
    }

    /** The CV chosen when the draft was asked for; a version since removed, or no longer a CV, reads as none. */
    private CvText cvOf(ClaimedReport report) {
        if (report.cvVersionId() == null) {
            return null;
        }
        AttachableDocument version = documents.attachableCvVersionOf(report.workspaceId(), report.personId(),
                report.cvVersionId()).orElse(null);
        if (version == null) {
            return null;
        }
        try (InputStream content = material.open(version.file())) {
            String text = ContactRedaction.redact(texts.readWhole(content.readAllBytes()));
            return new CvText(version.versionId(), version.file().fileName(), cut(text, MAX_CV_CHARACTERS));
        } catch (ApiException unreadable) {
            throw new DraftFailedException(ReportFailure.CV_UNREADABLE, "the chosen CV has no text to read");
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read the chosen CV", failure);
        }
    }

    /**
     * Newest call first, each line its time into the call, its speaker and their words; a colleague marked as such. A
     * call too long for what is left keeps its start and its end, and calls stop once too little is left for one.
     */
    static String transcriptsOf(List<TranscriptOnFile> calls) {
        List<String> read = new ArrayList<>();
        int left = MAX_TRANSCRIPT_CHARACTERS;
        for (TranscriptOnFile call : calls) {
            String heading = "Call of " + DAY.format(call.startsAt()) + "\n";
            int room = left - heading.length() - CallTranscriptText.MIDDLE_LEFT_OUT.length();
            if (room < LEAST_TRANSCRIPT_CHARACTERS) {
                break;
            }
            String block = heading + CallTranscriptText.keepStartAndEnd(ContactRedaction.redact(linesOf(call)), room);
            read.add(block);
            left -= block.length() + 2;
        }
        return String.join("\n\n", read);
    }

    static String notesOf(List<NoteOnFile> notes) {
        String text = notes.stream()
                .filter(note -> StringUtils.hasText(note.body()))
                .map(note -> "- " + DAY.format(note.writtenAt()) + ": "
                        + LINE_BREAK.matcher(ContactRedaction.redact(note.body().strip())).replaceAll(" "))
                .collect(Collectors.joining("\n"));
        return cut(text, MAX_NOTE_CHARACTERS);
    }

    private static String linesOf(TranscriptOnFile call) {
        StringBuilder text = new StringBuilder();
        for (SpokenLine line : call.lines()) {
            if (!StringUtils.hasText(line.text())) {
                continue;
            }
            String speaker = StringUtils.hasText(line.speaker()) ? line.speaker().strip() : "Unnamed speaker";
            text.append(CallTranscriptText.elapsed(call.startsAt(), line.at())).append(' ').append(speaker)
                    .append(line.team() ? " (your team)" : "").append(": ").append(line.text().strip()).append('\n');
        }
        return text.toString().strip();
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max).strip();
    }
}
