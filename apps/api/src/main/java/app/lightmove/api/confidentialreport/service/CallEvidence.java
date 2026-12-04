package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.joined;

import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.confidentialreport.model.DraftAlternative;
import app.lightmove.api.confidentialreport.model.DraftEvidence;
import app.lightmove.api.confidentialreport.model.DraftField;
import app.lightmove.api.core.text.service.SuppliedText;
import app.lightmove.api.notetaker.constant.CallSuggestionKind;
import app.lightmove.api.notetaker.model.PendingCallSuggestion;
import app.lightmove.api.notetaker.model.SuggestedValue;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.util.StringUtils;

/**
 * What a call nobody has applied said for one kind of value: the value, which call and when in it ({@code label}), and
 * the words it rests on ({@code said}, null where none were kept).
 */
record CallEvidence(String value, String label, String said) {

    private static final DateTimeFormatter CALL_DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
            .withZone(ZoneOffset.UTC);

    /**
     * The newest call with something to say for {@code kind}: a suggestion with no text for it is passed over, so it
     * neither blanks the value nor hides an older call that has one.
     */
    static Optional<CallEvidence> newest(List<PendingCallSuggestion> calls, CallSuggestionKind kind) {
        return calls.stream()
                .filter(call -> call.kind() == kind)
                .map(call -> new CallEvidence(valueOf(call), labelOf(call), SuppliedText.blankToNull(call.said())))
                .filter(evidence -> evidence.value() != null)
                .findFirst();
    }

    DraftField asField(DraftFieldKey key) {
        return DraftField.evidenced(key, value, ReportSource.CALL, label,
                said == null ? List.of() : List.of(new DraftEvidence(label, said)));
    }

    DraftAlternative asAlternative() {
        return new DraftAlternative(ReportSource.CALL, label, value, said);
    }

    private static String valueOf(PendingCallSuggestion call) {
        SuggestedValue value = call.value();
        if (value == null) {
            return null;
        }
        return call.kind() == CallSuggestionKind.LOCATION ? joined(", ", value.city(), value.country())
                : SuppliedText.blankToNull(value.text());
    }

    private static String labelOf(PendingCallSuggestion call) {
        String day = call.callStartsAt() == null ? "Call" : "Call · " + CALL_DAY.format(call.callStartsAt());
        return StringUtils.hasText(call.at()) ? day + ", " + call.at().strip() : day;
    }
}
