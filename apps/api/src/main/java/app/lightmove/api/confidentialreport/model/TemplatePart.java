package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One part of an uploaded template: the paragraph it is in, the words it replaces there ({@code replace}; the whole
 * paragraph where null), what the template asks in its own words ({@code asks}), what fills it and what an empty value
 * does. {@code guidance} is example or guidance text the content takes the place of; {@code drops} are the paragraphs
 * after it that go with it (further example bullets, the rest of a guidance passage). A custom part carries the {@code
 * label} it is shown under and the {@code instruction} the AI writes it to. {@code sure} is the reading's; a part it
 * was unsure of waits for an admin to confirm it.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplatePart(String id, String paragraph, @Nullable String replace, TemplatePartKind kind,
                           @Nullable ReportTemplateField field, @Nullable String label, @Nullable String instruction,
                           TemplateIfEmpty ifEmpty, String asks, boolean guidance, List<String> drops, boolean sure,
                           boolean confirmed) {

    public TemplatePart {
        drops = drops == null ? List.of() : List.copyOf(drops);
        ifEmpty = ifEmpty == null ? TemplateIfEmpty.HIDE : ifEmpty;
    }

    @JsonIgnore
    public boolean fills() {
        return kind != TemplatePartKind.STATIC && kind != TemplatePartKind.UNSUPPORTED && field != null;
    }

    /** Sure, confirmed, or nothing to confirm: a label kept as it is. */
    @JsonIgnore
    public boolean settled() {
        return sure || confirmed || kind == TemplatePartKind.STATIC;
    }

    public TemplatePart filledWith(TemplatePartKind newKind, @Nullable ReportTemplateField newField,
                                   @Nullable String newLabel, @Nullable String newInstruction,
                                   TemplateIfEmpty newIfEmpty) {
        return new TemplatePart(id, paragraph, replace, newKind, newField, newLabel, newInstruction, newIfEmpty, asks,
                guidance, drops, sure, true);
    }

    public TemplatePart confirmedAsIs() {
        return new TemplatePart(id, paragraph, replace, kind, field, label, instruction, ifEmpty, asks, guidance, drops,
                sure, true);
    }
}
