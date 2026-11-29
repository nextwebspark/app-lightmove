package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * A run of table rows ({@code d.t2.r3} to {@code d.t2.r8}) or paragraphs repeated once per item of a list field, first
 * and last inclusive. Where the reading was unsure of one, the parts inside it wait for an admin instead.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateRepeat(String id, ReportTemplateField field, String from, String to, boolean sure) {

    public boolean overRows() {
        return from.contains(".r") && to.contains(".r");
    }
}
