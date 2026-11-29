package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One part of an uploaded template: where it is ({@code replace} null for the whole paragraph), what the template asks,
 * what fills it, and the paragraphs that go with it ({@code drops}). {@code tag} is the tag a file uploaded with its
 * own tags carries there.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplatePart(String id, String paragraph, @Nullable String replace, TemplatePartKind kind,
                           @Nullable ReportTemplateField field, @Nullable String label, @Nullable String instruction,
                           TemplateIfEmpty ifEmpty, String asks, boolean guidance, List<String> drops,
                           @Nullable String tag, boolean sure, boolean confirmed) {

    public TemplatePart {
        drops = drops == null ? List.of() : List.copyOf(drops);
        ifEmpty = ifEmpty == null ? TemplateIfEmpty.HIDE : ifEmpty;
    }

    @JsonIgnore
    public boolean fills() {
        return kind.fills() && field != null;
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
                guidance, drops, tag, sure, true);
    }

    public TemplatePart confirmedAsIs() {
        return new TemplatePart(id, paragraph, replace, kind, field, label, instruction, ifEmpty, asks, guidance, drops,
                tag, sure, true);
    }

    /** Waiting for an admin again: what the reading said of it no longer holds. */
    public TemplatePart flagged() {
        return new TemplatePart(id, paragraph, replace, kind, field, label, instruction, ifEmpty, asks, guidance, drops,
                tag, false, false);
    }

    public TemplatePart withIfEmpty(TemplateIfEmpty newIfEmpty) {
        return new TemplatePart(id, paragraph, replace, kind, field, label, instruction, newIfEmpty, asks, guidance,
                drops, tag, sure, confirmed);
    }

    public TemplatePart withDrops(List<String> newDrops) {
        return new TemplatePart(id, paragraph, replace, kind, field, label, instruction, ifEmpty, asks, guidance,
                newDrops, tag, sure, confirmed);
    }

    /** This part under another's id: a confirmed part carried into a new reading. */
    public TemplatePart renumbered(String newId) {
        return new TemplatePart(newId, paragraph, replace, kind, field, label, instruction, ifEmpty, asks, guidance,
                drops, tag, sure, confirmed);
    }
}
