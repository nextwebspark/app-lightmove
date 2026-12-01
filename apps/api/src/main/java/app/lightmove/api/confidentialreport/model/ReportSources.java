package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.CandidateScorecardResponse;
import app.lightmove.api.notetaker.model.PendingCallSuggestion;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Everything a draft is made from, read once at its start. {@code candidate} is the staff read of the record — contacts
 * and package included, which never reach a prompt; {@code cv}, {@code transcripts} and {@code notes} are what the
 * model may read, contacts taken out. {@code cv} is null where none was chosen. {@code citizenship} is an ISO country
 * code a person recorded or confirmed (#1468), never sent to the model.
 */
public record ReportSources(CandidateResponse candidate, @Nullable String citizenship, ReportPosition position,
                            CvText cv, CandidateScorecardResponse assessment,
                            List<PendingCallSuggestion> callSuggestions, String transcripts, String notes,
                            boolean aiAllowed) {

    public ReportSources {
        callSuggestions = List.copyOf(callSuggestions);
    }

    public boolean hasCv() {
        return cv != null;
    }
}
