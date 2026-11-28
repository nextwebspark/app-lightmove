package app.lightmove.api.core.capability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;

/** The catalog refuses the start rather than offer a capability the gate could not check. */
class CapabilityCatalogTest {

    @Test
    @DisplayName("a well-declared capability is listed with its gate")
    void listsAWellDeclaredCapability() {
        CapabilityCatalog catalog = catalogOf(WellDeclared.class);
        assertThat(catalog.descriptors()).containsExactly(new CapabilityDescriptor("candidates.change_status",
                "candidates:write", "WORK_EXECUTE", CapabilityRisk.UPDATE, java.util.List.of(CapabilitySurface.MCP)));
    }

    @Test
    @DisplayName("a capability that does not take the caller and the position first stops the start")
    void refusesAMissingCaller() {
        assertThatThrownBy(() -> catalogOf(NoCaller.class)).hasMessageContaining("must take (CapabilityCaller");
    }

    @Test
    @DisplayName("a write behind a read scope stops the start")
    void refusesAWriteBehindARead() {
        assertThatThrownBy(() -> catalogOf(WriteBehindRead.class)).hasMessageContaining("UPDATE behind candidates:read");
    }

    @Test
    @DisplayName("two capabilities under one name stop the start")
    void refusesADuplicateName() {
        assertThatThrownBy(() -> catalogOf(WellDeclared.class, AlsoChangeStatus.class))
                .hasMessageContaining("Two capabilities are named candidates.change_status");
    }

    private static CapabilityCatalog catalogOf(Class<?>... beans) {
        GenericApplicationContext context = new GenericApplicationContext();
        for (Class<?> bean : beans) {
            context.registerBean(bean);
        }
        context.refresh();
        return new CapabilityCatalog(context);
    }

    @Capabilities
    static class WellDeclared {
        @Capability(name = "candidates.change_status", scope = ApiKeyScope.CANDIDATES_WRITE,
                action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.UPDATE, surfaces = CapabilitySurface.MCP)
        public void change(CapabilityCaller caller, UUID projectId) {
        }
    }

    @Capabilities
    static class AlsoChangeStatus {
        @Capability(name = "candidates.change_status", scope = ApiKeyScope.CANDIDATES_WRITE,
                action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.UPDATE, surfaces = CapabilitySurface.MCP)
        public void change(CapabilityCaller caller, UUID projectId) {
        }
    }

    @Capabilities
    static class NoCaller {
        @Capability(name = "candidates.change_status", scope = ApiKeyScope.CANDIDATES_WRITE,
                action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.UPDATE, surfaces = CapabilitySurface.MCP)
        public void change(UUID projectId) {
        }
    }

    @Capabilities
    static class WriteBehindRead {
        @Capability(name = "candidates.change_status", scope = ApiKeyScope.CANDIDATES_READ,
                action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.UPDATE, surfaces = CapabilitySurface.MCP)
        public void change(CapabilityCaller caller, UUID projectId) {
        }
    }
}
