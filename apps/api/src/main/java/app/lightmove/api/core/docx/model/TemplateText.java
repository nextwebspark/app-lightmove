package app.lightmove.api.core.docx.model;

import java.util.Objects;

/** Text for a {@code {{path}}} tag. Line breaks become line breaks in Word; blank text counts as absent. */
public record TemplateText(String text) implements TemplateValue {

    public TemplateText {
        Objects.requireNonNull(text, "text");
    }

    @Override
    public boolean isPresent() {
        return !text.isBlank();
    }
}
