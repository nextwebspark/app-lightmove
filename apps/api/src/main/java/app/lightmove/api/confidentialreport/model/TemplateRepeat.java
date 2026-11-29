package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * A run of an uploaded template repeated once per item of a list field: table rows ({@code d.t2.r3} to {@code d.t2.r8})
 * or paragraphs ({@code d.p20} to {@code d.p26}), the first and last inclusive. A repeat nested in another lies within
 * it.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateRepeat(String id, ReportTemplateField field, String from, String to, boolean sure,
                             boolean confirmed) {

    public boolean overRows() {
        return from.contains(".r") && to.contains(".r");
    }
}
