package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportSource;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * One employer of the career, or one school or course, as the review panel edits it: its heading ({@code title}) and
 * lines of text the report reads its rows from ({@code CareerLines}), and the parts a firm's own template writes for it
 * or its roles. Blank text leaves it out.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DraftEntry(String title, String text, ReportSource source, List<DraftEvidence> evidence,
                         List<DraftWrittenPart> written) {

    public DraftEntry {
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
        written = written == null ? List.of() : List.copyOf(written);
    }

    public DraftEntry(String title, String text, ReportSource source, List<DraftEvidence> evidence) {
        this(title, text, source, evidence, List.of());
    }

    public DraftEntry withWritten(List<DraftWrittenPart> parts) {
        return new DraftEntry(title, text, source, evidence, parts);
    }

    @JsonIgnore
    public boolean isEmpty() {
        return text == null || text.isBlank();
    }
}
