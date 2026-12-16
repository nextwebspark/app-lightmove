package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportSource;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A part a firm's own template asks for that no field holds, as its draft says it: the tag it fills, the label it is
 * shown under, and, inside an employer, the {@code role} it is written for (its place among the roles the entry's text
 * gives). A blank value leaves it out.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DraftWrittenPart(String tag, String label, @Nullable Integer role, @Nullable String value,
                               ReportSource source, List<DraftEvidence> evidence) {

    public DraftWrittenPart {
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
        value = value == null || value.isBlank() ? null : value.strip();
        source = value == null ? ReportSource.NONE : source;
    }

    public static DraftWrittenPart unwritten(String tag, String label, @Nullable Integer role) {
        return new DraftWrittenPart(tag, label, role, null, ReportSource.NONE, List.of());
    }

    public DraftWrittenPart written(WrittenPart part) {
        return new DraftWrittenPart(tag, label, role, part.text(), ReportSource.AI, part.evidence());
    }

    /** The same words in a place of the same part: under its label now, for the role it is now. */
    public DraftWrittenPart placedAt(String newLabel, @Nullable Integer newRole) {
        return new DraftWrittenPart(tag, newLabel, newRole, value, source, evidence);
    }

    /** The researcher's own words, or what was there kept as it was. */
    public DraftWrittenPart writtenAs(@Nullable String text) {
        String kept = text == null || text.isBlank() ? null : text.strip();
        if (Objects.equals(kept, value)) {
            return this;
        }
        return new DraftWrittenPart(tag, label, role, kept, ReportSource.YOU, List.of());
    }

    @JsonIgnore
    public boolean isEmpty() {
        return value == null;
    }
}
