package app.lightmove.api.assistant.tool;

import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.universe.model.UniverseToolContext;
import java.util.Map;
import java.util.UUID;
import org.springframework.ai.chat.model.ToolContext;

/**
 * What a tool knows about the request it runs in, set by the server and never by the model: who asked, in whose
 * workspace, on which project, and where its steps and proposed card are recorded. The project was authorised
 * once at the ask endpoint, which is why no tool takes a project id as an argument.
 */
public record AssistantToolContext(UUID userId, UUID workspaceId, UUID projectId, TurnRecorder recorder) {

    /** Every ask is gated {@code WORK_EXECUTE} on the project, so a tool always reads as staff. */
    public static final ProjectAudience AUDIENCE = ProjectAudience.STAFF;

    private static final String KEY = "assistant";

    public Map<String, Object> asMap() {
        return Map.of(KEY, this);
    }

    public static AssistantToolContext from(ToolContext toolContext) {
        return (AssistantToolContext) toolContext.getContext().get(KEY);
    }

    /** The same request as the shared toolkit takes it; built per call, after the agent refused a missing project. */
    public UniverseToolContext universe() {
        return UniverseToolContext.forAssistantAsk(userId, workspaceId, projectId);
    }
}
