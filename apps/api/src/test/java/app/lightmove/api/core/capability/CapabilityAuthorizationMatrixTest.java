package app.lightmove.api.core.capability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Every capability the catalog holds, against every caller the gate must refuse, called through its real proxy: a
 * credential without the scope, another workspace's credential, a member with no seat on the position, a workspace that
 * has not allowed writes, and a workspace key asking what only a person may do. A capability added to the catalog is
 * covered here by being declared; the gate refuses before a body runs, so its arguments need no meaning.
 */
@IntegrationTest
class CapabilityAuthorizationMatrixTest extends FlowTestSupport {

    @Autowired ApplicationContext context;
    @Autowired CapabilityCatalog catalog;
    @Autowired @FixtureJdbc JdbcTemplate db;

    private record Target(Object bean, Method method, Capability capability) {}

    @Test
    @DisplayName("every capability refuses a missing scope, another workspace, no seat, writes not allowed, and a "
            + "workspace key acting as a person")
    void everyCapabilityRefusesWhoItMust() throws Exception {
        String admin = adminOf(domain);
        UUID projectId = UUID.fromString(project(admin));
        UUID workspaceId = UUID.fromString(db.queryForObject("select workspace_id::text from app_lm_project where id = ?::uuid",
                String.class, projectId));
        UUID adminId = userIdOf("alok@" + domain);
        inviteAndAccept(admin, "Sara Al-Mansour", "sara@" + domain, "MEMBER");
        UUID unseated = userIdOf("sara@" + domain);
        String elsewhere = adminOf("other-" + domain);
        UUID outsiderId = userIdOf("alok@other-" + domain);
        UUID outsiderWorkspace = UUID.fromString(db.queryForObject(
                "select workspace_id::text from app_lm_workspace_member where user_id = ?::uuid", String.class,
                outsiderId));
        assertThat(elsewhere).isNotBlank();

        List<Target> targets = targets();
        assertThat(targets).extracting(target -> target.capability().name())
                .as("the matrix walks the whole catalog")
                .containsExactlyInAnyOrderElementsOf(catalog.descriptors().stream().map(CapabilityDescriptor::name)
                        .toList());

        allowWrites(admin, false);
        for (Target target : targets) {
            Capability capability = target.capability();
            String name = capability.name();
            boolean onPosition = capability.action().length == 1;
            CapabilitySurface surface = Arrays.asList(capability.surfaces()).contains(CapabilitySurface.PUBLIC_API)
                    ? CapabilitySurface.PUBLIC_API : capability.surfaces()[0];
            CallerVia via = surface == CapabilitySurface.MCP ? CallerVia.MCP_API_KEY
                    : surface == CapabilitySurface.ASSISTANT ? CallerVia.ASSISTANT : CallerVia.API_KEY_PERSONAL;

            assertRefused(name, target, caller(workspaceId, adminId, false, via, Set.of()), projectId,
                    ErrorCode.API_KEY_SCOPE_MISSING);

            if (capability.risk().writes() && surface != CapabilitySurface.ASSISTANT) {
                assertRefused(name + " (writes not allowed)", target, caller(workspaceId, adminId, false, via,
                        every()), projectId, ErrorCode.EXTERNAL_WRITES_DISABLED);
            }
            if (onPosition) {
                assertRefused(name + " (another workspace)", target, caller(outsiderWorkspace, outsiderId, false, via,
                        every()), projectId, capability.risk().writes() && surface != CapabilitySurface.ASSISTANT
                        ? ErrorCode.EXTERNAL_WRITES_DISABLED : ErrorCode.NOT_FOUND);
            }
        }

        allowWrites(admin, true);
        allowWrites(elsewhere, true);
        for (Target target : targets) {
            Capability capability = target.capability();
            String name = capability.name();
            CapabilitySurface surface = Arrays.asList(capability.surfaces()).contains(CapabilitySurface.PUBLIC_API)
                    ? CapabilitySurface.PUBLIC_API : capability.surfaces()[0];
            CallerVia via = surface == CapabilitySurface.MCP ? CallerVia.MCP_API_KEY
                    : surface == CapabilitySurface.ASSISTANT ? CallerVia.ASSISTANT : CallerVia.API_KEY_PERSONAL;
            if (capability.action().length == 1) {
                assertRefused(name + " (another workspace)", target, caller(outsiderWorkspace, outsiderId, false, via,
                        every()), projectId, ErrorCode.NOT_FOUND);
                assertRefused(name + " (no seat)", target, caller(workspaceId, unseated, false, via, every()),
                        projectId, ErrorCode.FORBIDDEN);
                String action = capability.action()[0].name();
                if (!action.equals("WORK_VIEW") && !action.equals("WORK_EXECUTE")) {
                    assertRefused(name + " (workspace key)", target, caller(workspaceId, adminId, true,
                            CallerVia.API_KEY_SERVICE, every()), projectId, ErrorCode.FORBIDDEN);
                }
            } else if (capability.risk().writes()) {
                assertRefused(name + " (workspace key)", target, caller(workspaceId, adminId, true,
                        CallerVia.API_KEY_SERVICE, every()), projectId, ErrorCode.API_KEY_ON_BEHALF_OF_REQUIRED);
            }
        }
    }

    private void assertRefused(String what, Target target, CapabilityCaller caller, UUID projectId, ErrorCode expected)
            throws Exception {
        try {
            target.method().invoke(target.bean(), argumentsFor(target.method(), caller, projectId));
        } catch (InvocationTargetException thrown) {
            if (thrown.getCause() instanceof ApiException refused) {
                assertThat(refused.getCode()).as(what).isEqualTo(expected);
                return;
            }
            throw thrown;
        }
        fail(what + " was let through; expected " + expected);
    }

    /** The caller, the position for a capability on one, and nothing that means anything after that. */
    private static Object[] argumentsFor(Method method, CapabilityCaller caller, UUID projectId) {
        Class<?>[] types = method.getParameterTypes();
        Object[] arguments = new Object[types.length];
        arguments[0] = caller;
        for (int i = 1; i < types.length; i++) {
            arguments[i] = types[i] == UUID.class ? (i == 1 ? projectId : UUID.randomUUID())
                    : types[i] == long.class ? 0L : types[i] == int.class ? 0 : types[i] == boolean.class ? false
                    : null;
        }
        return arguments;
    }

    private List<Target> targets() {
        List<Target> targets = new ArrayList<>();
        for (Object bean : context.getBeansWithAnnotation(Capabilities.class).values()) {
            for (Method method : AopUtils.getTargetClass(bean).getDeclaredMethods()) {
                Capability capability = method.getAnnotation(Capability.class);
                if (capability != null) {
                    targets.add(new Target(bean, method, capability));
                }
            }
        }
        return targets;
    }

    private static CapabilityCaller caller(UUID workspaceId, UUID userId, boolean service, CallerVia via,
                                           Set<ApiKeyScope> scopes) {
        return new CapabilityCaller(workspaceId, userId, service, via, UUID.randomUUID(), null, scopes, null, null,
                null);
    }

    private static Set<ApiKeyScope> every() {
        return EnumSet.copyOf(ApiKeyScope.dataScopes());
    }

    private UUID userIdOf(String email) {
        return UUID.fromString(db.queryForObject("select id::text from app_lm_user where email = ?", String.class,
                email));
    }

    private void allowWrites(String admin, boolean allowed) throws Exception {
        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicApi\":%s,\"mcp\":%s}".formatted(allowed, allowed)))
                .andExpect(status().isOk());
    }

    private String adminOf(String emailDomain) throws Exception {
        String alok = "alok@" + emailDomain;
        createWorkspace(verifiedUser("Alok Kumar", alok), "Matrix Firm");
        return login(alok);
    }

    private String project(String admin) throws Exception {
        String clientId = body(mvc.perform(post("/api/v1/clients").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customName\":\"Client " + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        return body(mvc.perform(post("/api/v1/projects").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"" + clientId + "\",\"positionTitle\":\"Group CFO\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
    }
}
