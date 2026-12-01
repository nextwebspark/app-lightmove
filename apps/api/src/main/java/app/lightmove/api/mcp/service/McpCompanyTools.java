package app.lightmove.api.mcp.service;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.publicapi.capability.ReadCapabilities;
import app.lightmove.api.core.security.apikey.PublicApiAuthorizer;
import app.lightmove.api.mcp.constant.McpResponseFormat;
import app.lightmove.api.mcp.dto.McpCandidateRow;
import app.lightmove.api.mcp.dto.McpCompanyDetail;
import app.lightmove.api.mcp.dto.McpCompanyPage;
import app.lightmove.api.mcp.dto.McpCompanyRow;
import app.lightmove.api.mcp.model.McpRowsPage;
import app.lightmove.api.mcp.model.McpToolScopes;
import io.modelcontextprotocol.common.McpTransportContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** The companies a position has filed, one stage at a time. */
@Component
@RequiredArgsConstructor
public class McpCompanyTools {

    static final String LIST = "uncava_list_companies";
    static final String GET = "uncava_get_company";

    private final McpToolCalls calls;
    private final ReadCapabilities capabilities;
    private final PublicApiAuthorizer authorizer;
    private final McpPaging paging;

    @McpTool(name = LIST, generateOutputSchema = true, title = "List a position's companies",
            description = "List the companies a position has filed at one stage — inUniverse (the default), "
                    + "shortlisted or declined — newest first, a page at a time. Use it to see a market or a "
                    + "shortlist; to see the executives at those companies too, in one call, use "
                    + "uncava_get_universe. Example: stage \"shortlisted\" lists the shortlist.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    @McpToolScopes(ApiKeyScope.COMPANIES_READ)
    public McpCompanyPage listCompanies(
            McpTransportContext context,
            @McpToolParam(description = "The position's id, from uncava_search_positions") UUID positionId,
            @McpToolParam(description = "inUniverse (the default), shortlisted or declined", required = false)
            String stage,
            @McpToolParam(description = "The nextCursor of the previous page; omit for the first", required = false)
            String cursor,
            @McpToolParam(description = "Rows per page, 1 to 100; 25 when omitted", required = false) Integer limit,
            @McpToolParam(description = "concise (the default): names, stages, industry and country; detailed: "
                    + "every field", required = false) String response_format) {
        return calls.call(context, LIST, positionId, caller -> {
            McpResponseFormat format = McpResponseFormat.parse(response_format);
            McpRowsPage<McpCompanyRow> page = paging.page(cursor, limit,
                    (number, size) -> capabilities.companies(McpToolCalls.capabilityCallerOf(context), positionId, stage, number, size),
                    company -> McpCompanyRow.of(company, format.isDetailed()));
            return new McpCompanyPage(page.rows(), page.totalCount(), page.nextCursor(), page.notice());
        }, page -> page.companies().size());
    }

    @McpTool(name = GET, generateOutputSchema = true, title = "Get one of a position's companies",
            description = "Read one company of a position by its id, from uncava_list_companies, with the executives "
                    + "mapped at it a page at a time. Use it to look into one company; to read a whole stage with its "
                    + "executives at once, use uncava_get_universe. The executives come only where this connection "
                    + "holds candidates:read.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    @McpToolScopes(ApiKeyScope.COMPANIES_READ)
    public McpCompanyDetail getCompany(
            McpTransportContext context,
            @McpToolParam(description = "The position's id, from uncava_search_positions") UUID positionId,
            @McpToolParam(description = "The company's id within the position, from uncava_list_companies")
            UUID companyId,
            @McpToolParam(description = "The nextCursor of the previous page of executives; omit for the first",
                    required = false) String cursor,
            @McpToolParam(description = "Executives per page, 1 to 100; 25 when omitted", required = false)
            Integer limit,
            @McpToolParam(description = "concise (the default) or detailed: every field of the company and each "
                    + "executive", required = false) String response_format) {
        return calls.call(context, GET, positionId, caller -> {
            McpResponseFormat format = McpResponseFormat.parse(response_format);
            authorizer.requireProjectRead(caller.reader(), positionId);
            String notFound = "No company " + companyId + " is on this position. Find it with uncava_list_companies.";
            McpCompanyRow company = McpCompanyRow.of(McpToolCalls.foundOr(
                    () -> capabilities.company(McpToolCalls.capabilityCallerOf(context), positionId, companyId, 0, 1).company(), notFound), format.isDetailed());
            if (!caller.holds(ApiKeyScope.CANDIDATES_READ)) {
                return new McpCompanyDetail(company, null, null, null, null);
            }
            McpRowsPage<McpCandidateRow> page = paging.page(cursor, limit,
                    (number, size) -> capabilities.candidates(McpToolCalls.capabilityCallerOf(context), positionId, null, companyId, null, null,
                            number, size),
                    candidate -> McpCandidateRow.of(candidate, format.isDetailed()));
            return new McpCompanyDetail(company, page.rows(), page.totalCount(), page.nextCursor(), page.notice());
        }, company -> 1 + (company.executives() == null ? 0 : company.executives().size()));
    }
}
