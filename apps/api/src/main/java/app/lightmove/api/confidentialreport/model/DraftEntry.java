package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportSource;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * One employer of the career, or one school or course, as the review panel edits it: its heading ({@code title}) and
 * lines of text the report reads its rows from ({@code CareerLines}). Blank text leaves it out.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DraftEntry(String title, String text, ReportSource source, List<DraftEvidence> evidence) {

    public DraftEntry {
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
    }

    public DraftEntry writtenAs(String edited) {
        return new DraftEntry(title, edited == null ? "" : edited.strip(), ReportSource.YOU, List.of());
    }

    @JsonIgnore
    public boolean isEmpty() {
        return text == null || text.isBlank();
    }
}
