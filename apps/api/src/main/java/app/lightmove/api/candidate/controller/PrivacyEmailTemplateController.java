package app.lightmove.api.candidate.controller;

import app.lightmove.api.candidate.constant.PrivacyEmailKind;
import app.lightmove.api.candidate.dto.PrivacyEmailTemplateResponse;
import app.lightmove.api.candidate.dto.UpdatePrivacyEmailTemplateRequest;
import app.lightmove.api.candidate.service.PrivacyEmailTemplateService;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.core.config.DataProtectionSettings;
import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.RequireWorkspacePermission;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Settings → Data & retention → Candidate privacy: the firm's own words for an email sent in its name (#1477). */
@RestController
@RequestMapping("/api/v1/workspace/privacy-email-templates/{kind}")
@RequiredArgsConstructor
@ConditionalOnProperty(name = DataProtectionSettings.SWITCH, havingValue = "true")
public class PrivacyEmailTemplateController {

    private final PrivacyEmailTemplateService templates;

    @GetMapping
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public PrivacyEmailTemplateResponse template(@AuthenticationPrincipal AuthPrincipal principal,
                                                 @PathVariable String kind) {
        return templates.templateOf(principal.requireWorkspaceId(), kindOf(kind));
    }

    @PutMapping
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public PrivacyEmailTemplateResponse change(@AuthenticationPrincipal AuthPrincipal principal,
                                               @PathVariable String kind,
                                               @Valid @RequestBody UpdatePrivacyEmailTemplateRequest request,
                                               HttpServletRequest httpRequest) {
        return templates.change(principal.userId(), principal.requireWorkspaceId(), kindOf(kind), request,
                httpRequest);
    }

    @DeleteMapping
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public PrivacyEmailTemplateResponse reset(@AuthenticationPrincipal AuthPrincipal principal,
                                              @PathVariable String kind, HttpServletRequest httpRequest) {
        return templates.reset(principal.userId(), principal.requireWorkspaceId(), kindOf(kind), httpRequest);
    }

    private static PrivacyEmailKind kindOf(String wire) {
        return ApiValueEnum.require(PrivacyEmailKind.class, wire, "email template");
    }
}
