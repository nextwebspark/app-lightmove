package app.lightmove.api.common.language.dto;

import java.util.List;

/** The languages a person may pick here, English first. */
public record LanguagesResponse(List<LanguageOptionResponse> languages) {}
