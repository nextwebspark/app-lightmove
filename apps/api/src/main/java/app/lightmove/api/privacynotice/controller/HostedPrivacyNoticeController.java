package app.lightmove.api.privacynotice.controller;

import app.lightmove.api.core.config.DataProtectionSettings;
import app.lightmove.api.privacynotice.dto.HostedPrivacyNoticeResponse;
import app.lightmove.api.privacynotice.service.HostedPrivacyNoticeService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A firm's standard privacy notice (V285): public, no session; the key names the firm and opens nothing else. */
@RestController
@RequestMapping("/api/v1/privacy/notices/{key}")
@RequiredArgsConstructor
@ConditionalOnProperty(name = DataProtectionSettings.SWITCH, havingValue = "true")
public class HostedPrivacyNoticeController {

    private final HostedPrivacyNoticeService notices;

    @GetMapping
    public HostedPrivacyNoticeResponse open(@PathVariable String key, HttpServletRequest request) {
        return notices.open(key, request);
    }
}
