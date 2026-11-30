package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.DraftNotice;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The values a report will say, each with where it came from, as the review panel shows and edits them. The package
 * and the competency scores are not here: they are read from the record and the Assessment tab when the report is
 * created, and changed there. {@code attachments} are the person's documents its PDF is to carry, in order; {@code
 * written}, the parts a firm's own template asks for at its top level; {@code places}, every place it asks for one.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReportDraft(List<DraftField> fields, List<DraftEntry> career, List<DraftEntry> education,
                          List<DraftEntry> training, Set<DraftNotice> notices, List<UUID> attachments,
                          List<DraftWrittenPart> written, List<WrittenPlace> places) {

    public ReportDraft {
        fields = List.copyOf(fields);
        career = List.copyOf(career);
        education = List.copyOf(education);
        training = List.copyOf(training);
        notices = Set.copyOf(notices);
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
        written = written == null ? List.of() : List.copyOf(written);
        places = places == null ? List.of() : List.copyOf(places);
    }

    public ReportDraft(List<DraftField> fields, List<DraftEntry> career, List<DraftEntry> education,
                       List<DraftEntry> training, Set<DraftNotice> notices, List<UUID> attachments) {
        this(fields, career, education, training, notices, attachments, List.of(), List.of());
    }

    public ReportDraft withAttachments(List<UUID> documentIds) {
        return new ReportDraft(fields, career, education, training, notices, documentIds, written, places);
    }

    /** The parts a firm's own template writes: those at the top, and each entry's. */
    public ReportDraft withWritten(List<DraftWrittenPart> top, List<DraftEntry> newCareer,
                                   List<DraftEntry> newEducation, List<DraftEntry> newTraining) {
        return new ReportDraft(fields, newCareer, newEducation, newTraining, notices, attachments, top, places);
    }

    public ReportDraft withPlaces(List<WrittenPlace> newPlaces) {
        return new ReportDraft(fields, career, education, training, notices, attachments, written, newPlaces);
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
}
