package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * One value of a draft and where it came from. Where the sources disagree it carries their {@code alternatives} and no
 * value until the researcher picks one or writes their own ({@code settled}); a blank value leaves its part out.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DraftField(DraftFieldKey key, String value, ReportSource source, String from, List<DraftEvidence> evidence,
                         List<DraftAlternative> alternatives, boolean settled) {

    public DraftField {
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
        alternatives = alternatives == null ? List.of() : List.copyOf(alternatives);
    }

    public static DraftField of(DraftFieldKey key, String value, ReportSource source) {
        return new DraftField(key, blankToNull(value), blankToNull(value) == null ? ReportSource.NONE : source, null,
                List.of(), List.of(), true);
    }

    public static DraftField evidenced(DraftFieldKey key, String value, ReportSource source, String from,
                                       List<DraftEvidence> evidence) {
        return new DraftField(key, blankToNull(value), blankToNull(value) == null ? ReportSource.NONE : source, from,
                evidence, List.of(), true);
    }

    /** Two or more sources disagree: nothing is said until the researcher settles it. */
    public static DraftField disputed(DraftFieldKey key, List<DraftAlternative> alternatives) {
        return new DraftField(key, null, ReportSource.NONE, null, List.of(), alternatives, false);
    }

    @JsonIgnore
    public boolean isEmpty() {
        return value == null;
    }

    /** The researcher's own words, settling it whatever the sources said. */
    public DraftField writtenAs(String text) {
        return new DraftField(key, blankToNull(text), ReportSource.YOU, null, List.of(), alternatives, true);
    }

    /** One of the sources' values, picked by the researcher. */
    public DraftField picked(int index) {
        DraftAlternative chosen = alternatives.get(index);
        return new DraftField(key, chosen.value(), chosen.source(), chosen.from(),
                chosen.quote() == null ? List.of() : List.of(new DraftEvidence(chosen.from(), chosen.quote())),
                alternatives, true);
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
