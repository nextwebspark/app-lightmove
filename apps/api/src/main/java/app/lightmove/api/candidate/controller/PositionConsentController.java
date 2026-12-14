package app.lightmove.api.candidate.controller;

import app.lightmove.api.candidate.dto.PositionConsentsResponse;
import app.lightmove.api.candidate.service.ConsentChoiceService;
import app.lightmove.api.core.config.DataProtectionSettings;
import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.core.security.rbac.RequireProjectPermission;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Where each candidate's consent answers leave them on a position (V280). {@code WORK_EXECUTE}, never
 * {@code WORK_VIEW}: what a person agreed to is the firm's working fact, and a client seat holds {@code WORK_VIEW}.
 */
@RestController
@RequestMapping("/api/v1/projects/{projectId}")
@RequiredArgsConstructor
@ConditionalOnProperty(name = DataProtectionSettings.SWITCH, havingValue = "true")
public class PositionConsentController {

    private final ConsentChoiceService choices;

    @GetMapping("/consents")
    @RequireProjectPermission(ProjectAction.WORK_EXECUTE)
    public PositionConsentsResponse list(@AuthenticationPrincipal AuthPrincipal principal,
                                         @PathVariable UUID projectId) {
        return choices.positionConsentsOf(principal.requireWorkspaceId(), projectId);
    }
}
