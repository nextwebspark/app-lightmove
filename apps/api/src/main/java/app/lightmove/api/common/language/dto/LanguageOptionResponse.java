package app.lightmove.api.common.language.dto;

import app.lightmove.api.common.language.constant.Language;
import app.lightmove.api.common.language.constant.LanguageStatus;

public record LanguageOptionResponse(String code, String name, LanguageStatus status) {

    public static LanguageOptionResponse of(Language language) {
        return new LanguageOptionResponse(language.code(), language.ownName(), language.status());
    }
}
