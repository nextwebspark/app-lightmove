package app.lightmove.api.mcp.service;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.mcp.model.McpToolScopes;
import app.lightmove.api.publicapi.capability.TaskCapabilities;
import app.lightmove.api.publicapi.dto.PublicTasks;
import io.modelcontextprotocol.common.McpTransportContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** The tasks on a position's executives, read through the capability the public API reads them with. */
@Component
@RequiredArgsConstructor
public class McpTaskTools {

    static final String LIST_TASKS = "uncava_list_tasks";

    private final McpToolCalls calls;
    private final TaskCapabilities tasks;

    @McpTool(name = LIST_TASKS, generateOutputSchema = true, title = "List an executive's tasks",
            description = "List the tasks planned on one of a position's executives: the open ones, soonest due "
                    + "first, then the latest done, each with who it is for and when it is due.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    @McpToolScopes(ApiKeyScope.TASKS_READ)
    public PublicTasks listTasks(
            McpTransportContext context,
            @McpToolParam(description = "The position's id, from uncava_search_positions") UUID positionId,
            @McpToolParam(description = "The executive's id, from uncava_list_candidates") UUID candidateId) {
        return calls.call(context, LIST_TASKS, positionId, caller -> McpToolCalls.foundOr(() -> tasks.list(
                        McpToolCalls.capabilityCallerOf(context), positionId, candidateId),
                "No executive " + candidateId + " is on this position."), found -> found.tasks().size());
    }
}
