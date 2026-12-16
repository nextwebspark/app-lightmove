package app.lightmove.api.core.docx.model;

/** A yes or no that shows a section, or its inverted section, and prints nothing itself. */
public record TemplateFlag(boolean on) implements TemplateValue {

    public static final TemplateFlag ON = new TemplateFlag(true);
    public static final TemplateFlag OFF = new TemplateFlag(false);

    public static TemplateFlag of(boolean on) {
        return on ? ON : OFF;
    }

    @Override
    public boolean isPresent() {
        return on;
    }
}
