package app.lightmove.api.core.docx.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Named values, one scope of a template: the root a document is filled from, or one item of a list. A name missing here
 * is looked up in the scopes around it, as mustache does; an absent value is simply left out of the map.
 */
public record TemplateFields(Map<String, TemplateValue> fields) implements TemplateValue {

    public TemplateFields {
        fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    public static TemplateFieldsBuilder builder() {
        return new TemplateFieldsBuilder();
    }

    public Optional<TemplateValue> field(String name) {
        return Optional.ofNullable(fields.get(name));
    }

    @Override
    public boolean isPresent() {
        return true;
    }
}
