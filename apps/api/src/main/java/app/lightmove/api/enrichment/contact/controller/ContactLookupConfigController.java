package app.lightmove.api.enrichment.contact.controller;

import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.RequireWorkspacePermission;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.enrichment.contact.dto.ContactLookupConfigResponse;
import app.lightmove.api.enrichment.contact.dto.UpdateContactLookupRequest;
import app.lightmove.api.enrichment.contact.service.ContactLookupSettingsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Whether the drawer offers the Find buttons, and the admin's switch for them (#1480). The read takes no
 * {@code @PreAuthorize}: {@code /api/v1/**} already requires a verified principal, and a pure CLIENT holds no workspace
 * action to name.
 */
@RestController
@RequiredArgsConstructor
public class ContactLookupConfigController {

    private final ContactLookupSettingsService settings;

    @GetMapping("/api/v1/contact-lookup/config")
    public ContactLookupConfigResponse config(@AuthenticationPrincipal AuthPrincipal principal) {
        return settings.configOf(principal.requireWorkspaceId());
    }

    @PutMapping("/api/v1/workspace/contact-lookup")
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public ContactLookupConfigResponse change(@AuthenticationPrincipal AuthPrincipal principal,
                                              @Valid @RequestBody UpdateContactLookupRequest request,
                                              HttpServletRequest httpRequest) {
        return settings.change(principal.userId(), principal.requireWorkspaceId(), request.enabled(), httpRequest);
    }
}
