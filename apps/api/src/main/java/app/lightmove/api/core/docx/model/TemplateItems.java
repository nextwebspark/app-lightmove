package app.lightmove.api.core.docx.model;

import java.util.List;

/** A list a section repeats over, each item its own scope; {@code {{.}}} is the item itself. */
public record TemplateItems(List<TemplateValue> items) implements TemplateValue {

    public TemplateItems {
        items = List.copyOf(items);
    }

    public static TemplateItems of(List<? extends TemplateValue> items) {
        return new TemplateItems(List.copyOf(items));
    }

    public static TemplateItems ofTexts(List<String> texts) {
        return new TemplateItems(texts.stream().<TemplateValue>map(TemplateText::new).toList());
    }

    @Override
    public boolean isPresent() {
        return !items.isEmpty();
    }
}
