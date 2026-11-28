package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.DraftNotice;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The values a report will say, each with where it came from, as the review panel shows and edits them. The package
 * and the competency scores are not here: they are read from the record and the Assessment tab when the report is
 * created, and changed there.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReportDraft(List<DraftField> fields, List<DraftEntry> career, List<DraftEntry> education,
                          List<DraftEntry> training, Set<DraftNotice> notices) {

    public ReportDraft {
        fields = List.copyOf(fields);
        career = List.copyOf(career);
        education = List.copyOf(education);
        training = List.copyOf(training);
        notices = Set.copyOf(notices);
    }

    public Optional<DraftField> field(DraftFieldKey key) {
        return fields.stream().filter(field -> field.key() == key).findFirst();
    }

    /** The value a key holds, settled and non-blank; empty otherwise. */
    public Optional<String> valueOf(DraftFieldKey key) {
        return field(key).filter(DraftField::settled).map(DraftField::value);
    }

    public long unsettledCount() {
        return fields.stream().filter(field -> !field.settled()).count();
    }

    public long emptyCount() {
        return fields.stream().filter(field -> field.settled() && field.isEmpty()).count();
    }

    public boolean holds(ReportSource source) {
        return fields.stream().anyMatch(field -> field.source() == source)
                || Stream.of(career, education, training).flatMap(List::stream)
                        .anyMatch(entry -> entry.source() == source);
    }
}
