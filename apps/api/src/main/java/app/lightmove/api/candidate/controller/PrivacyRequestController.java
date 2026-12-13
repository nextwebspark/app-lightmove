package app.lightmove.api.candidate.controller;

import app.lightmove.api.candidate.dto.LogPrivacyRequestRequest;
import app.lightmove.api.candidate.dto.PrivacyRequestResponse;
import app.lightmove.api.candidate.dto.PrivacyRequestsResponse;
import app.lightmove.api.candidate.service.PrivacyRequestService;
import app.lightmove.api.core.config.DataProtectionSettings;
import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.RequireWorkspacePermission;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Settings → Data & retention's privacy requests ({@code PRIVACY_REQUEST_MANAGE}): the open ones, logging one, and marking one answered. */
@RestController
@RequestMapping("/api/v1/workspace/privacy-requests")
@RequiredArgsConstructor
@ConditionalOnProperty(name = DataProtectionSettings.SWITCH, havingValue = "true")
public class PrivacyRequestController {

    private final PrivacyRequestService privacyRequests;

    @GetMapping
    @RequireWorkspacePermission(WorkspaceAction.PRIVACY_REQUEST_MANAGE)
    public PrivacyRequestsResponse open(@AuthenticationPrincipal AuthPrincipal principal) {
        return privacyRequests.open(principal.requireWorkspaceId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequireWorkspacePermission(WorkspaceAction.PRIVACY_REQUEST_MANAGE)
    public PrivacyRequestResponse log(@AuthenticationPrincipal AuthPrincipal principal,
                                      @Valid @RequestBody LogPrivacyRequestRequest request,
                                      HttpServletRequest httpRequest) {
        return privacyRequests.log(principal.requireWorkspaceId(), principal.userId(), request, httpRequest);
    }

    @PostMapping("/{requestId}/answered")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequireWorkspacePermission(WorkspaceAction.PRIVACY_REQUEST_MANAGE)
    public void markAnswered(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable UUID requestId,
                             HttpServletRequest httpRequest) {
        privacyRequests.markAnswered(principal.requireWorkspaceId(), principal.userId(), requestId, httpRequest);
    }
}
