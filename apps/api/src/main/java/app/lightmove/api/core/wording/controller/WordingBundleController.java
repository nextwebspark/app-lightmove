package app.lightmove.api.core.wording.controller;

import app.lightmove.api.core.wording.constant.WordingSurface;
import app.lightmove.api.core.wording.dto.WordingBundleResponse;
import app.lightmove.api.core.wording.model.ServedWording;
import app.lightmove.api.core.wording.service.Wording;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The screens' wording edits, for every visitor: the sign-in and privacy pages are read before anyone signs in, and
 * the text is what those screens show anyway. Revalidated on every fetch, so a publish reaches an open screen at its
 * next check; an unchanged bundle answers 304.
 */
@RestController
@RequestMapping("/api/v1/wording")
@RequiredArgsConstructor
public class WordingBundleController {

    private final Wording wording;

    /** Spring answers a matching {@code If-None-Match} with 304 from the entity's ETag (weak tags and lists included). */
    @GetMapping
    public ResponseEntity<WordingBundleResponse> bundle() {
        ServedWording served = wording.served();
        if (served.version() == 0) {
            // The release could not be read: an empty bundle would replace a browser's good copy with the shipped text.
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore()).build();
        }
        return ResponseEntity.ok()
                .eTag(served.screensTag())
                .cacheControl(CacheControl.noCache())
                .body(new WordingBundleResponse(served.version(), served.texts().get(WordingSurface.SCREENS)));
    }
}
