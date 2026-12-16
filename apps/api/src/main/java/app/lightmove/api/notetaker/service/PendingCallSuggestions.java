package app.lightmove.api.notetaker.service;

import app.lightmove.api.notetaker.model.CallSuggestion;
import app.lightmove.api.notetaker.model.MeetingRecording;
import app.lightmove.api.notetaker.model.PendingCallSuggestion;
import app.lightmove.api.notetaker.repository.MeetingRecordingRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the calls a position recorded with a person suggest that the record does not yet say, newest call first, for a
 * reader outside {@code notetaker}: a confidential report sets them beside the record's value where the two disagree.
 */
@Service
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class PendingCallSuggestions {

    private final MeetingRecordingRepository recordings;

    @Transactional(readOnly = true)
    public List<PendingCallSuggestion> of(UUID workspaceId, UUID projectId, UUID personId) {
        return recordings.findByWorkspaceIdAndProjectIdAndPersonIdOrderByStartsAtDescCreatedAtDesc(workspaceId,
                        projectId, personId).stream()
                .filter(recording -> recording.getSuggestions() != null)
                .flatMap(recording -> recording.getSuggestions().stream()
                        .filter(CallSuggestion::isPending)
                        .map(suggestion -> pendingOf(recording, suggestion)))
                .toList();
    }

    private static PendingCallSuggestion pendingOf(MeetingRecording recording, CallSuggestion suggestion) {
        return new PendingCallSuggestion(suggestion.kind(), suggestion.value(), suggestion.said(), suggestion.at(),
                recording.getStartsAt());
    }
}
