package app.lightmove.api.core.config;

/** {@code lightmove.languages.*}: whether a language still being translated may be picked here (dev, test, e2e). */
public record LanguageSettings(boolean showHidden) {

    public static LanguageSettings defaults() {
        return new LanguageSettings(false);
    }
}
