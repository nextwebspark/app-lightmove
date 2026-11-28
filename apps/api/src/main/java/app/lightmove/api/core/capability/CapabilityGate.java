package app.lightmove.api.core.capability;

import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.rbac.ProjectAccess;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.WorkspaceAccess;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.project.repository.ProjectRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.aopalliance.intercept.MethodInvocation;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;

/**
 * The one door every {@link Capability} passes, whichever surface called it. In order: the deployment's switch for
 * writes on that surface (a 404 when off, as a switched-off API is), the scope, the workspace's own policy, then the
 * caller's live project action re-read from the database — exactly the action the SPA's route asks. The body then
 * runs scoped to the caller's workspace, and every call, refused or not, is one {@code CAPABILITY_CALL} line.
 */
@Component
@RequiredArgsConstructor
public class CapabilityGate {

    private final ProjectAccess projectAccess;
    private final WorkspaceAccess workspaceAccess;
    private final ProjectRepository projects;
    private final ExternalWritePolicy policy;
    private final LightMoveProperties properties;
    private final Validator validator;
    private final AuditService audit;
    private final Clock clock;

    Object invoke(MethodInvocation invocation) throws Throwable {
        Method method = AopUtils.getMostSpecificMethod(invocation.getMethod(),
                invocation.getThis() == null ? invocation.getMethod().getDeclaringClass()
                        : AopUtils.getTargetClass(invocation.getThis()));
        Capability capability = AnnotatedElementUtils.findMergedAnnotation(method, Capability.class);
        if (capability == null) {
            return invocation.proceed();
        }
        Object[] arguments = invocation.getArguments();
        CapabilityCaller caller = (CapabilityCaller) arguments[0];
        UUID projectId = capability.action().length == 1 ? (UUID) arguments[1] : null;
        Instant started = clock.instant();
        try {
            // The caller's workspace by name: an MCP tool may run off the request's thread, where no principal is.
            Object result = WorkspaceScope.call(caller.workspaceId(), () -> {
                CapabilityCaller effective = authorize(capability, caller, projectId);
                validate(arguments);
                arguments[0] = effective;
                CallerVia outer = CapabilityCallContext.enter(effective.via());
                try {
                    return proceed(invocation);
                } finally {
                    CapabilityCallContext.leave(outer);
                }
            });
            // A read's success is its surface's line (PUBLIC_API_READ, MCP_TOOL_CALL), counting the rows that left;
            // a write's is this one, and so is every refusal.
            if (capability.risk().writes()) {
                record(capability, caller, projectId, started).record();
            }
            return result;
        } catch (RuntimeException refused) {
            record(capability, caller, projectId, started).failed()
                    .reason(refused instanceof ApiException api ? api.getCode().name()
                            : refused.getClass().getSimpleName())
                    .record();
            throw refused;
        }
    }

    /** The caller the body runs as: the one that came, or a workspace key narrowed to the member it acts for. */
    private CapabilityCaller authorize(Capability capability, CapabilityCaller caller, @Nullable UUID projectId) {
        CapabilitySurface surface = caller.via().surface();
        if (Arrays.stream(capability.surfaces()).noneMatch(surface::equals)) {
            throw new IllegalStateException(capability.name() + " is not offered on " + surface);
        }
        if (capability.risk().writes() && !writesSwitchedOn(surface)) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        for (ApiKeyScope scope : scopesOf(capability)) {
            if (!caller.holds(scope)) {
                throw ApiException.withProperty(ErrorCode.API_KEY_SCOPE_MISSING, "requiredScope", scope.value());
            }
        }
        if (capability.risk().writes() && !policy.allowsWrites(caller.workspaceId(), surface)) {
            throw ApiException.of(ErrorCode.EXTERNAL_WRITES_DISABLED);
        }
        CapabilityCaller effective = onBehalfOf(caller);
        if (capability.workspaceAction().length == 1) {
            // What no single position holds — opening one, whose creator becomes its lead — is a person's to do. A
            // workspace key's one exception is browsing the workspace's positions, which it reads in whole already.
            if (effective.actsForWorkspace()) {
                if (capability.workspaceAction()[0] == WorkspaceAction.PROJECT_BROWSE && !capability.risk().writes()) {
                    return effective;
                }
                throw ApiException.of(ErrorCode.API_KEY_ON_BEHALF_OF_REQUIRED);
            }
            workspaceAccess.requireAction(effective.actorUserId(), effective.workspaceId(),
                    capability.workspaceAction()[0]);
            return effective;
        }
        ProjectAction action = capability.action()[0];
        if (effective.actsForWorkspace()) {
            // A workspace key works every position of its workspace, as its scopes allow, and runs none of them.
            if (action != ProjectAction.WORK_VIEW && action != ProjectAction.WORK_EXECUTE) {
                throw ApiException.of(ErrorCode.FORBIDDEN);
            }
            projects.requireInWorkspace(projectId, effective.workspaceId());
        } else {
            projectAccess.requireAction(effective.actorUserId(), effective.workspaceId(), projectId, action);
        }
        return effective;
    }

    /** Narrows, never widens: the member must be active staff here, and their own permissions then bound the call. */
    private CapabilityCaller onBehalfOf(CapabilityCaller caller) {
        UUID member = caller.onBehalfOf();
        if (member == null) {
            return caller;
        }
        if (!caller.actsForWorkspace() || !workspaceAccess.isStaff(member, caller.workspaceId())) {
            throw ApiException.of(ErrorCode.API_KEY_ON_BEHALF_OF_INVALID);
        }
        return caller.actingFor(member);
    }

    private static List<ApiKeyScope> scopesOf(Capability capability) {
        List<ApiKeyScope> scopes = new ArrayList<>(List.of(capability.scope()));
        scopes.addAll(List.of(capability.alsoScopes()));
        return scopes;
    }

    private boolean writesSwitchedOn(CapabilitySurface surface) {
        return switch (surface) {
            case PUBLIC_API -> properties.publicApi().writesEnabled();
            case MCP -> properties.mcp().writesEnabled();
            case ASSISTANT -> properties.assistant().writesEnabled();
        };
    }

    /** Every record argument but the caller, by its own constraints: an MCP call reaches here unvalidated. */
    private void validate(Object[] arguments) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (int i = 1; i < arguments.length; i++) {
            if (arguments[i] instanceof Record input) {
                Set<ConstraintViolation<Record>> violations = validator.validate(input);
                violations.forEach(violation ->
                        fieldErrors.putIfAbsent(violation.getPropertyPath().toString(), violation.getMessage()));
            }
        }
        if (!fieldErrors.isEmpty()) {
            throw ApiException.withFields(ErrorCode.VALIDATION_FAILED, fieldErrors);
        }
    }

    private static Object proceed(MethodInvocation invocation) {
        try {
            return invocation.proceed();
        } catch (RuntimeException | Error unchecked) {
            throw unchecked;
        } catch (Throwable checked) {
            throw new IllegalStateException(checked);
        }
    }

    private AuditService.Builder record(Capability capability, CapabilityCaller caller, @Nullable UUID projectId,
                                        Instant started) {
        AuditService.Builder event = audit.event(ProjectEventType.CAPABILITY_CALL)
                .actor(caller.actorUserId())
                .workspace(caller.workspaceId());
        if (projectId != null) {
            event.target(AuditService.PROJECT_TARGET, projectId);
        }
        return event
                .origin(caller.ipAddress(), caller.userAgent())
                .detail("capability", capability.name())
                .detail("via", caller.via().name())
                .detail("credentialId", caller.credentialId().toString())
                .detailIfPresent("clientId", caller.clientId())
                .detailIfPresent("onBehalfOf", caller.onBehalfOf() == null ? null : caller.onBehalfOf().toString())
                .detail("latencyMs", Duration.between(started, clock.instant()).toMillis());
    }
}
