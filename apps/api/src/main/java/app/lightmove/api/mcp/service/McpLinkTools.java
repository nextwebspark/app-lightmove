package app.lightmove.api.mcp.service;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.mcp.model.McpToolScopes;
import app.lightmove.api.publicapi.capability.HandoffCapabilities;
import app.lightmove.api.publicapi.constant.HandoffAction;
import app.lightmove.api.publicapi.dto.PublicHandoff;
import io.modelcontextprotocol.common.McpTransportContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** Links into Uncava for what no tool does, so the person finishes it there themselves. */
@Component
@RequiredArgsConstructor
public class McpLinkTools {

    static final String LINK_TO_SCREEN = "uncava_link_to_screen";

    private final McpToolCalls calls;
    private final HandoffCapabilities handoffs;

    @McpTool(name = LINK_TO_SCREEN, generateOutputSchema = true, title = "Link to a screen in Uncava",
            description = "When the person asks for something no tool here does - sending an email, booking a "
                    + "call, finding an email or phone, removing an executive, enrolling executives in a sequence, "
                    + "importing a spreadsheet - get the link to the screen in Uncava where they do it, and give it "
                    + "to them. Never say it is done. The link opens in their own signed-in Uncava, so it works "
                    + "only for someone who may open the position.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    @McpToolScopes(ApiKeyScope.PROJECTS_READ)
    public PublicHandoff linkToScreen(
            McpTransportContext context,
            @McpToolParam(description = "The position's id, from uncava_search_positions") UUID positionId,
            @McpToolParam(description = "What the link is for: " + HandoffAction.TOKENS) String action,
            @McpToolParam(description = "The executive's id, from uncava_list_candidates, for an action on an "
                    + "executive", required = false) UUID candidateId,
            @McpToolParam(description = "The company's id, from uncava_list_companies, for open_company",
                    required = false) UUID companyId) {
        return calls.call(context, LINK_TO_SCREEN, positionId, caller -> McpToolCalls.foundOr(() -> handoffs.link(
                        McpToolCalls.capabilityCallerOf(context), positionId, action, candidateId, companyId),
                "No such executive or company is on this position."), found -> 1);
    }

}
