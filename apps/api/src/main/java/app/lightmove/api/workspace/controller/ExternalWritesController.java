package app.lightmove.api.workspace.controller;

import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.RequireWorkspacePermission;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.workspace.dto.ExternalWritesResponse;
import app.lightmove.api.workspace.dto.UpdateExternalWritesRequest;
import app.lightmove.api.workspace.service.ExternalWriteSettingsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Settings → API keys: whether this workspace lets data be changed through keys and AI apps. The admin's alone. */
@RestController
@RequestMapping("/api/v1/workspace/external-writes")
@RequiredArgsConstructor
public class ExternalWritesController {

    private final ExternalWriteSettingsService settings;

    @GetMapping
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public ExternalWritesResponse get(@AuthenticationPrincipal AuthPrincipal principal) {
        return settings.get(principal.requireWorkspaceId());
    }

    @PutMapping
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public ExternalWritesResponse change(@AuthenticationPrincipal AuthPrincipal principal,
                                         @Valid @RequestBody UpdateExternalWritesRequest request,
                                         HttpServletRequest httpRequest) {
        return settings.change(principal.userId(), principal.requireWorkspaceId(), request, httpRequest);
    }
}
