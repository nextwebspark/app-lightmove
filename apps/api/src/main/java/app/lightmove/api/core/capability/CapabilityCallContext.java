package app.lightmove.api.core.capability;

import java.util.Optional;

/**
 * Which door the change running on this thread came through, while a capability's body runs: what a webhook names as
 * its actor's {@code via}, so an integration can skip the echo of its own write. Empty outside a capability, which is
 * the SPA, a job or a webhook from a provider.
 */
public final class CapabilityCallContext {

    private static final ThreadLocal<CallerVia> CURRENT = new ThreadLocal<>();

    private CapabilityCallContext() {}

    public static Optional<CallerVia> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    static CallerVia enter(CallerVia via) {
        CallerVia outer = CURRENT.get();
        CURRENT.set(via);
        return outer;
    }

    static void leave(CallerVia outer) {
        if (outer == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(outer);
        }
    }
}
