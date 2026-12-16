package app.lightmove.api.mcp.service;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.mcp.model.McpToolScopes;
import app.lightmove.api.publicapi.capability.DocumentCapabilities;
import app.lightmove.api.publicapi.dto.PublicDocuments;
import io.modelcontextprotocol.common.McpTransportContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * The documents on a position's executives, listed through the capability the public API lists them with. Their bytes
 * move over the public API alone: a model is told what is filed, never handed a CV.
 */
@Component
@RequiredArgsConstructor
public class McpDocumentTools {

    static final String LIST_DOCUMENTS = "uncava_list_documents";

    private final McpToolCalls calls;
    private final DocumentCapabilities documents;

    @McpTool(name = LIST_DOCUMENTS, generateOutputSchema = true, title = "List an executive's documents",
            description = "List the documents filed on one of a position's executives (CVs, cover letters, "
                    + "references and others), each with its files' names, types, sizes and dates. The contents are "
                    + "not readable through this tool.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    @McpToolScopes(ApiKeyScope.DOCUMENTS_READ)
    public PublicDocuments listDocuments(
            McpTransportContext context,
            @McpToolParam(description = "The position's id, from uncava_search_positions") UUID positionId,
            @McpToolParam(description = "The executive's id, from uncava_list_candidates") UUID candidateId) {
        return calls.call(context, LIST_DOCUMENTS, positionId, caller -> McpToolCalls.foundOr(() -> documents.list(
                        McpToolCalls.capabilityCallerOf(context), positionId, candidateId),
                "No executive " + candidateId + " is on this position."), found -> found.documents().size());
    }
}
