package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

/**
 * A run of table rows ({@code d.t2.r3} to {@code d.t2.r8}) or paragraphs repeated once per item of a list field, first
 * and last inclusive: the template's first example of one item. The further examples after it ({@code examplesFrom} to
 * {@code examplesTo}) are taken out of the tagged copy unless an admin keeps them. Where the reading was unsure of a
 * repeat, the parts inside it wait for an admin instead.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateRepeat(String id, ReportTemplateField field, String from, String to, boolean sure,
                             @Nullable String examplesFrom, @Nullable String examplesTo, boolean keepExamples,
                             boolean confirmed) {

    public TemplateRepeat(String id, ReportTemplateField field, String from, String to, boolean sure) {
        this(id, field, from, to, sure, null, null, false, false);
    }

    public boolean overRows() {
        return from.contains(".r") && to.contains(".r");
    }

    public boolean hasExamples() {
        return examplesFrom != null && examplesTo != null;
    }

    /** Its examples go from the tagged copy. */
    public boolean removesExamples() {
        return hasExamples() && !keepExamples;
    }

    public boolean settled() {
        return sure || confirmed;
    }

    public TemplateRepeat startingAt(String newFrom) {
        return new TemplateRepeat(id, field, newFrom, to, sure, examplesFrom, examplesTo, keepExamples, confirmed);
    }

    public TemplateRepeat withUnit(String newTo, @Nullable String newExamplesFrom, @Nullable String newExamplesTo) {
        return new TemplateRepeat(id, field, from, newTo, sure, newExamplesFrom, newExamplesTo, keepExamples,
                confirmed);
    }

    /** Waiting for an admin: what the reading said of it does not hold as it stands. */
    public TemplateRepeat flagged() {
        return new TemplateRepeat(id, field, from, to, false, examplesFrom, examplesTo, keepExamples, false);
    }

    public TemplateRepeat confirmedKeeping(boolean keep) {
        return new TemplateRepeat(id, field, from, to, sure, examplesFrom, examplesTo, keep, true);
    }
}
