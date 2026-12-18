package app.lightmove.api.common.language.constant;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * The languages Uncava's text exists in (docs/languages.md). English is the source every other language is translated
 * from. Adding one is a constant here, its catalogue files and a glossary column; the SPA's {@code languages.ts}
 * mirrors this list and {@code languages.test.ts} holds the two together.
 */
public enum Language {
    EN("en", "English", "en-GB", LanguageStatus.OFFERED),
    DE("de", "Deutsch", "de-DE", LanguageStatus.HIDDEN),
    FR("fr", "Français", "fr-FR", LanguageStatus.HIDDEN),
    ES("es", "Español", "es-ES", LanguageStatus.HIDDEN),
    IT("it", "Italiano", "it-IT", LanguageStatus.HIDDEN),
    NL("nl", "Nederlands", "nl-NL", LanguageStatus.HIDDEN),
    PL("pl", "Polski", "pl-PL", LanguageStatus.HIDDEN),
    PT("pt", "Português", "pt-PT", LanguageStatus.HIDDEN);

    private final String code;
    private final String ownName;
    private final Locale formatLocale;
    private final LanguageStatus status;

    Language(String code, String ownName, String formatTag, LanguageStatus status) {
        this.code = code;
        this.ownName = ownName;
        this.formatLocale = Locale.forLanguageTag(formatTag);
        this.status = status;
    }

    public String code() {
        return code;
    }

    /** The language's name in itself, as every picker shows it. */
    public String ownName() {
        return ownName;
    }

    /** The region whose dates, numbers and plural rules the language's text follows. */
    public Locale formatLocale() {
        return formatLocale;
    }

    public LanguageStatus status() {
        return status;
    }

    public static Optional<Language> ofCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String wanted = code.trim().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(language -> language.code.equals(wanted)).findFirst();
    }
}
