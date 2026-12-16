package app.lightmove.api.mcp.service;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.mcp.model.McpToolScopes;
import app.lightmove.api.publicapi.capability.CompanyCapabilities;
import app.lightmove.api.publicapi.dto.PublicMarketCompanies;
import io.modelcontextprotocol.common.McpTransportContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** The market a position draws its companies from, read through the capability the public API reads it with. */
@Component
@RequiredArgsConstructor
public class McpMarketTools {

    static final String SEARCH_MARKET = "uncava_search_market";

    private final McpToolCalls calls;
    private final CompanyCapabilities companies;

    @McpTool(name = SEARCH_MARKET, generateOutputSchema = true, title = "Search the market for a position",
            description = "Find companies in the market (the universe a position draws its companies from) by name, "
                    + "best match first, each with the stage the position already holds it at, or null when it does "
                    + "not. Use it to find a company's apolloAccountId before adding it with uncava_add_companies. "
                    + "Example: query \"ACWA\".",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    @McpToolScopes(ApiKeyScope.COMPANIES_READ)
    public PublicMarketCompanies searchMarket(
            McpTransportContext context,
            @McpToolParam(description = "The position's id, from uncava_search_positions") UUID positionId,
            @McpToolParam(description = "At least two characters of the company's name") String query,
            @McpToolParam(description = "How many to answer, 1 to 25; 10 when omitted", required = false)
            Integer limit) {
        return calls.call(context, SEARCH_MARKET, positionId, caller -> companies.searchMarket(
                McpToolCalls.capabilityCallerOf(context), positionId, query, limit), found -> found.companies().size());
    }
}
