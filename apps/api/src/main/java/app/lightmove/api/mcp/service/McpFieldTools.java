package app.lightmove.api.mcp.service;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.mcp.model.McpToolScopes;
import app.lightmove.api.publicapi.capability.FieldCapabilities;
import app.lightmove.api.publicapi.capability.PeopleCapabilities;
import app.lightmove.api.publicapi.dto.PublicColumns;
import app.lightmove.api.publicapi.dto.PublicTags;
import io.modelcontextprotocol.common.McpTransportContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** A position's own columns and the workspace's tags, read through the capabilities the public API reads them with. */
@Component
@RequiredArgsConstructor
public class McpFieldTools {

    static final String LIST_COLUMNS = "uncava_list_columns";
    static final String LIST_TAGS = "uncava_list_tags";

    private final McpToolCalls calls;
    private final FieldCapabilities fields;
    private final PeopleCapabilities people;

    @McpTool(name = LIST_COLUMNS, generateOutputSchema = true, title = "List a position's own columns",
            description = "List the columns a position adds to its companies and executives, each with the key a "
                    + "value is set under and the type it must be. Call it before setting a value.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    @McpToolScopes(ApiKeyScope.PROJECTS_READ)
    public PublicColumns listColumns(
            McpTransportContext context,
            @McpToolParam(description = "The position's id, from uncava_search_positions") UUID positionId) {
        return calls.call(context, LIST_COLUMNS, positionId,
                caller -> fields.list(McpToolCalls.capabilityCallerOf(context), positionId),
                found -> found.columns().size());
    }

    @McpTool(name = LIST_TAGS, generateOutputSchema = true, title = "List the workspace's tags",
            description = "List the tags the workspace gives the people of its talent pool, retired ones marked.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    @McpToolScopes(ApiKeyScope.PEOPLE_READ)
    public PublicTags listTags(McpTransportContext context) {
        return calls.call(context, LIST_TAGS, null, caller -> people.tags(McpToolCalls.capabilityCallerOf(context)),
                found -> found.tags().size());
    }
}
