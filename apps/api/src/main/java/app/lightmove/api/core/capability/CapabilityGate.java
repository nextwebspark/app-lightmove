package app.lightmove.api.core.capability;

import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.rbac.ProjectAccess;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.project.repository.ProjectRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.aopalliance.intercept.MethodInvocation;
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
        UUID projectId = (UUID) arguments[1];
        Instant started = clock.instant();
        try {
            // The caller's workspace by name: an MCP tool may run off the request's thread, where no principal is.
            Object result = WorkspaceScope.call(caller.workspaceId(), () -> {
                authorize(capability, caller, projectId);
                validate(arguments);
                return proceed(invocation);
            });
            record(capability, caller, projectId, started).record();
            return result;
        } catch (RuntimeException refused) {
            record(capability, caller, projectId, started).failed()
                    .reason(refused instanceof ApiException api ? api.getCode().name()
                            : refused.getClass().getSimpleName())
                    .record();
            throw refused;
        }
    }

    private void authorize(Capability capability, CapabilityCaller caller, UUID projectId) {
        CapabilitySurface surface = caller.via().surface();
        if (Arrays.stream(capability.surfaces()).noneMatch(surface::equals)) {
            throw new IllegalStateException(capability.name() + " is not offered on " + surface);
        }
        if (capability.risk().writes()) {
            if (!writesSwitchedOn(surface)) {
                throw ApiException.of(ErrorCode.NOT_FOUND);
            }
            // A workspace key writes once it acts as a service account of its own; until then it never may.
            if (caller.isService()) {
                throw ApiException.withProperty(ErrorCode.API_KEY_SCOPE_MISSING, "requiredScope",
                        capability.scope().value());
            }
        }
        if (!caller.holds(capability.scope())) {
            throw ApiException.withProperty(ErrorCode.API_KEY_SCOPE_MISSING, "requiredScope",
                    capability.scope().value());
        }
        if (capability.risk().writes() && !policy.allowsWrites(caller.workspaceId(), surface)) {
            throw ApiException.of(ErrorCode.EXTERNAL_WRITES_DISABLED);
        }
        if (caller.isService()) {
            if (capability.action() != ProjectAction.WORK_VIEW) {
                throw ApiException.of(ErrorCode.FORBIDDEN);
            }
            projects.requireInWorkspace(projectId, caller.workspaceId());
        } else {
            projectAccess.requireAction(caller.userId(), caller.workspaceId(), projectId, capability.action());
        }
    }

    private boolean writesSwitchedOn(CapabilitySurface surface) {
        return switch (surface) {
            case PUBLIC_API -> properties.publicApi().writesEnabled();
            case MCP -> properties.mcp().writesEnabled();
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

    private AuditService.Builder record(Capability capability, CapabilityCaller caller, UUID projectId,
                                        Instant started) {
        return audit.event(ProjectEventType.CAPABILITY_CALL)
                .actor(caller.userId())
                .workspace(caller.workspaceId())
                .target(AuditService.PROJECT_TARGET, projectId)
                .origin(caller.ipAddress(), caller.userAgent())
                .detail("capability", capability.name())
                .detail("via", caller.via().name())
                .detail("credentialId", caller.credentialId().toString())
                .detailIfPresent("clientId", caller.clientId())
                .detail("latencyMs", Duration.between(started, clock.instant()).toMillis());
    }
}
