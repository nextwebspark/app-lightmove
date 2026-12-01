package app.lightmove.api.core.capability;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * One thing a caller outside the SPA may do, on a method of a {@link Capabilities} bean. {@link CapabilityGate} runs
 * every check before the method does — the switch, the workspace's policy, the scope and the caller's live action —
 * so the method itself only maps and calls the service the screens call. It is gated on exactly one of a project
 * {@link #action} (the method then takes the {@link CapabilityCaller} first and the position's {@code UUID} second) or
 * a {@link #workspaceAction} (the caller first); {@link CapabilityCatalog} refuses the start otherwise.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Capability {

    /** {@code <resource>.<verb>}, unique, and the name the audit line and the catalog snapshot carry. */
    String name();

    ApiKeyScope scope();

    /** Further scopes the capability needs as well, every one of them, as a stage read with its executives does. */
    ApiKeyScope[] alsoScopes() default {};

    /** The project action the SPA's own route asks; none for a capability gated on a {@link #workspaceAction}. */
    ProjectAction[] action() default {};

    /**
     * The workspace action the SPA's own route asks, for a capability no single position holds (creating one). A
     * workspace key never holds one itself: it names the member it acts for.
     */
    WorkspaceAction[] workspaceAction() default {};

    CapabilityRisk risk();

    CapabilitySurface[] surfaces();
}
