package app.lightmove.api.common.language.model;

import app.lightmove.api.common.language.constant.Language;
import java.util.Objects;

/** The language one person reads in one workspace, and the two choices it is settled from; {@code own} may be null. */
public record LanguagePreferences(Language effective, Language own, Language workspace) {

    public LanguagePreferences {
        Objects.requireNonNull(effective, "effective");
        Objects.requireNonNull(workspace, "workspace");
    }
}
