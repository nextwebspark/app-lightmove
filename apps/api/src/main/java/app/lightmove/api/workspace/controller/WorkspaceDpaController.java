package app.lightmove.api.workspace.controller;

import app.lightmove.api.core.security.controller.AuthResponseAssembler;
import app.lightmove.api.core.security.dto.UserResponse;
import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.RequireWorkspacePermission;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.workspace.dto.AcceptDpaRequest;
import app.lightmove.api.workspace.service.DpaAcceptanceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The DPA sheet's tick (#1332): an admin accepts the current agreement for the firm, answered with the new {@code /me}. */
@RestController
@RequiredArgsConstructor
public class WorkspaceDpaController {

    private final DpaAcceptanceService dpaAcceptance;
    private final AuthResponseAssembler assembler;

    @PostMapping("/api/v1/workspace/dpa-acceptance")
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public UserResponse accept(@AuthenticationPrincipal AuthPrincipal principal,
                               @Valid @RequestBody AcceptDpaRequest request, HttpServletRequest httpRequest) {
        dpaAcceptance.accept(principal.userId(), principal.requireWorkspaceId(), request.version(), httpRequest);
        return assembler.userIn(principal.userId(), principal.workspaceId());
    }
}
