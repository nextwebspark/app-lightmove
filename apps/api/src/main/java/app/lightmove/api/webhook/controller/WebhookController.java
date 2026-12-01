package app.lightmove.api.webhook.controller;

import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.RequireWorkspacePermission;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.webhook.dto.UpdateWebhookEndpointRequest;
import app.lightmove.api.webhook.dto.WebhookDeliveryResponse;
import app.lightmove.api.webhook.dto.WebhookEndpointRequest;
import app.lightmove.api.webhook.dto.WebhookEndpointResponse;
import app.lightmove.api.webhook.dto.WebhookSecretResponse;
import app.lightmove.api.webhook.service.WebhookEndpointService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Settings → Webhooks: the admin's alone, and only in a session; no key or AI app reaches it. */
@RestController
@RequestMapping("/api/v1/workspace/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookEndpointService webhooks;

    @GetMapping
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public List<WebhookEndpointResponse> list(@AuthenticationPrincipal AuthPrincipal principal) {
        return webhooks.list(principal.requireWorkspaceId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public WebhookSecretResponse create(@AuthenticationPrincipal AuthPrincipal principal,
                                        @Valid @RequestBody WebhookEndpointRequest request,
                                        HttpServletRequest httpRequest) {
        return webhooks.create(principal.userId(), principal.requireWorkspaceId(), request, httpRequest);
    }

    @PatchMapping("/{endpointId}")
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public WebhookEndpointResponse update(@AuthenticationPrincipal AuthPrincipal principal,
                                          @PathVariable UUID endpointId,
                                          @Valid @RequestBody UpdateWebhookEndpointRequest request,
                                          HttpServletRequest httpRequest) {
        return webhooks.update(principal.userId(), principal.requireWorkspaceId(), endpointId, request, httpRequest);
    }

    @DeleteMapping("/{endpointId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public void delete(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable UUID endpointId,
                       HttpServletRequest httpRequest) {
        webhooks.delete(principal.userId(), principal.requireWorkspaceId(), endpointId, httpRequest);
    }

    @PostMapping("/{endpointId}/secret")
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public WebhookSecretResponse rotateSecret(@AuthenticationPrincipal AuthPrincipal principal,
                                              @PathVariable UUID endpointId, HttpServletRequest httpRequest) {
        return webhooks.rotateSecret(principal.userId(), principal.requireWorkspaceId(), endpointId, httpRequest);
    }

    @PostMapping("/{endpointId}/test")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public void sendTest(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable UUID endpointId) {
        webhooks.sendTest(principal.userId(), principal.requireWorkspaceId(), endpointId);
    }

    @GetMapping("/{endpointId}/deliveries")
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public List<WebhookDeliveryResponse> deliveries(@AuthenticationPrincipal AuthPrincipal principal,
                                                    @PathVariable UUID endpointId) {
        return webhooks.deliveries(principal.requireWorkspaceId(), endpointId);
    }

    @PostMapping("/{endpointId}/deliveries/{deliveryId}/redeliver")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @RequireWorkspacePermission(WorkspaceAction.WORKSPACE_MANAGE)
    public void redeliver(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable UUID endpointId,
                          @PathVariable UUID deliveryId) {
        webhooks.redeliver(principal.requireWorkspaceId(), endpointId, deliveryId);
    }
}
