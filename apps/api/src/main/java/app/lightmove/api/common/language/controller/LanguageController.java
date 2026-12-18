package app.lightmove.api.common.language.controller;

import app.lightmove.api.common.language.dto.LanguageOptionResponse;
import app.lightmove.api.common.language.dto.LanguagesResponse;
import app.lightmove.api.common.language.service.Languages;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public: the sign-in pages offer a language before anyone signs in. */
@RestController
@RequestMapping("/api/v1/languages")
@RequiredArgsConstructor
public class LanguageController {

    private final Languages languages;

    @GetMapping
    public ResponseEntity<LanguagesResponse> shown() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(new LanguagesResponse(languages.shown().stream().map(LanguageOptionResponse::of).toList()));
    }
}
