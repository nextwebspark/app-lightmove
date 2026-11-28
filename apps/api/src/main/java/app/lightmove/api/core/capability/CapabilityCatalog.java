package app.lightmove.api.core.capability;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.ReflectionUtils;

/**
 * Every capability the deployment offers, read once at startup. Fails the start rather than serve a capability the
 * gate could not check: a method whose first two parameters are not the caller and the position, a name used twice,
 * a write behind a read scope, or a read behind a write scope.
 */
@Component
public class CapabilityCatalog {

    private static final Pattern NAME = Pattern.compile("[a-z]+(\\.[a-z_]+)+");

    private final List<CapabilityDescriptor> descriptors;

    public CapabilityCatalog(ApplicationContext context) {
        List<CapabilityDescriptor> found = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (Object bean : context.getBeansWithAnnotation(Capabilities.class).values()) {
            ReflectionUtils.doWithMethods(AopUtils.getTargetClass(bean),
                    method -> found.add(describe(method, names)),
                    method -> method.isAnnotationPresent(Capability.class));
        }
        found.sort(Comparator.comparing(CapabilityDescriptor::name));
        this.descriptors = List.copyOf(found);
    }

    public List<CapabilityDescriptor> descriptors() {
        return descriptors;
    }

    private static CapabilityDescriptor describe(Method method, Set<String> names) {
        Capability capability = method.getAnnotation(Capability.class);
        String name = capability.name();
        boolean onPosition = capability.action().length == 1 && capability.workspaceAction().length == 0;
        boolean onWorkspace = capability.workspaceAction().length == 1 && capability.action().length == 0;
        if (!onPosition && !onWorkspace) {
            throw new IllegalStateException("Capability " + name + " must name one action or one workspace action");
        }
        Class<?>[] parameters = method.getParameterTypes();
        if (parameters.length < 1 || parameters[0] != CapabilityCaller.class
                || (onPosition && (parameters.length < 2 || parameters[1] != UUID.class))) {
            throw new IllegalStateException("Capability " + name + " must take (CapabilityCaller"
                    + (onPosition ? ", UUID projectId" : "") + ", …)");
        }
        if (!NAME.matcher(name).matches()) {
            throw new IllegalStateException("Capability name " + name + " is not <resource>.<verb>");
        }
        if (!names.add(name)) {
            throw new IllegalStateException("Two capabilities are named " + name);
        }
        ApiKeyScope scope = capability.scope();
        if (scope == ApiKeyScope.MCP_USE || scope.isWrite() != capability.risk().writes()) {
            throw new IllegalStateException("Capability " + name + " is " + capability.risk() + " behind "
                    + scope.value());
        }
        if (Arrays.stream(capability.alsoScopes())
                .anyMatch(also -> also == ApiKeyScope.MCP_USE || also.isWrite() != capability.risk().writes())) {
            throw new IllegalStateException("Capability " + name + " asks a scope unlike its own as well");
        }
        if (capability.surfaces().length == 0) {
            throw new IllegalStateException("Capability " + name + " is offered on no surface");
        }
        String action = onPosition ? capability.action()[0].name() : "workspace:" + capability.workspaceAction()[0];
        return new CapabilityDescriptor(name, scope.value(), action, capability.risk(),
                Arrays.stream(capability.surfaces()).sorted().toList());
    }
}
