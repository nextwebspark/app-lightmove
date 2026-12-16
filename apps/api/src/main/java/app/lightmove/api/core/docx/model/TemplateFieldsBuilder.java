package app.lightmove.api.core.docx.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Builds {@link TemplateFields}, leaving out what is absent so a section on it shows nothing. */
public final class TemplateFieldsBuilder {

    private static final Pattern NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

    private final Map<String, TemplateValue> fields = new LinkedHashMap<>();

    TemplateFieldsBuilder() {
    }

    /** Blank or null text is left out. */
    public TemplateFieldsBuilder text(String name, String text) {
        return text == null || text.isBlank() ? this : put(name, new TemplateText(text));
    }

    /**
     * Text that may be missing but is printed in a line with other text ({@code {{name}}\t{{span}}}): blank prints
     * nothing, and the tag is not reported as unresolved.
     */
    public TemplateFieldsBuilder textOrEmpty(String name, String text) {
        return put(name, new TemplateText(text == null ? "" : text));
    }

    public TemplateFieldsBuilder flag(String name, boolean on) {
        return put(name, TemplateFlag.of(on));
    }

    /** An empty list is left out. */
    public TemplateFieldsBuilder items(String name, List<? extends TemplateValue> items) {
        return items == null || items.isEmpty() ? this : put(name, TemplateItems.of(items));
    }

    /** An empty list is left out. */
    public TemplateFieldsBuilder texts(String name, List<String> texts) {
        List<String> present = texts == null ? List.of() : texts.stream().filter(t -> t != null && !t.isBlank()).toList();
        return present.isEmpty() ? this : put(name, TemplateItems.ofTexts(present));
    }

    /** Null, or fields with nothing in them, are left out. */
    public TemplateFieldsBuilder fields(String name, TemplateFields value) {
        return value == null || value.fields().isEmpty() ? this : put(name, value);
    }

    public TemplateFieldsBuilder image(String name, TemplateImage image) {
        return image == null ? this : put(name, image);
    }

    public TemplateFields build() {
        return new TemplateFields(fields);
    }

    private TemplateFieldsBuilder put(String name, TemplateValue value) {
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("a template field name is a letter then letters, digits or _: " + name);
        }
        fields.put(name, value);
        return this;
    }
}
