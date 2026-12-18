package app.lightmove.api.core.security.dto;

import app.lightmove.api.common.language.model.LanguagePreferences;

/** Language codes: the one the person reads in, their own choice (null follows the workspace) and the workspace's. */
public record UserLanguageResponse(String effective, String own, String workspace) {

    public static UserLanguageResponse of(LanguagePreferences preferences) {
        return new UserLanguageResponse(preferences.effective().code(),
                preferences.own() == null ? null : preferences.own().code(), preferences.workspace().code());
    }
}
