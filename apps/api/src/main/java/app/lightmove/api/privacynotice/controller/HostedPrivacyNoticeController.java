package app.lightmove.api.privacynotice.controller;

import app.lightmove.api.core.config.DataProtectionSettings;
import app.lightmove.api.privacynotice.dto.StandardNoticePageResponse;
import app.lightmove.api.privacynotice.service.HostedPrivacyNoticeService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A firm's standard privacy notice (V285): public, no session; the key names the firm and opens nothing else. */
@RestController
@RequestMapping("/api/v1/privacy/notices/{key}")
@RequiredArgsConstructor
@ConditionalOnProperty(name = {DataProtectionSettings.SWITCH, DataProtectionSettings.STANDARD_NOTICE_SWITCH},
        havingValue = "true")
public class HostedPrivacyNoticeController {

    private static final CacheControl PUBLIC_TEXT = CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic();

    private final HostedPrivacyNoticeService notices;

    @GetMapping
    public ResponseEntity<StandardNoticePageResponse> open(@PathVariable String key, HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(PUBLIC_TEXT).body(notices.open(key, request));
    }
}
