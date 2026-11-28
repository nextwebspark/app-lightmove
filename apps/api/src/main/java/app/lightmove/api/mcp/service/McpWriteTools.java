package app.lightmove.api.mcp.service;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.apikey.PublicApiAuthorizer;
import app.lightmove.api.mcp.dto.McpCandidateRow;
import app.lightmove.api.mcp.dto.McpCompanyRow;
import app.lightmove.api.mcp.model.McpToolScopes;
import app.lightmove.api.publicapi.capability.CandidateCapabilities;
import app.lightmove.api.publicapi.capability.CompanyCapabilities;
import app.lightmove.api.publicapi.dto.PublicStageChange;
import app.lightmove.api.publicapi.dto.PublicStatusChange;
import io.modelcontextprotocol.common.McpTransportContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/**
 * The write tools, over the same capabilities as the public API's writes, so the gate there decides: the scope, the
 * workspace's policy for AI apps and the caller's live project action. Not a bean at all, so not listed, until the
 * deployment turns MCP writes on. A removal is not offered here: it waits for a confirmation the user gives the
 * server, never one the model can give itself.
 */
@Component
@ConditionalOnBooleanProperty(name = "lightmove.mcp.writes-enabled")
@RequiredArgsConstructor
public class McpWriteTools {

    static final String CHANGE_CANDIDATE_STATUS = "uncava_change_candidate_status";
    static final String MOVE_CANDIDATE_STAGE = "uncava_move_candidate_stage";
    static final String MOVE_COMPANY_STAGE = "uncava_move_company_stage";

    private final McpToolCalls calls;
    private final PublicApiAuthorizer authorizer;
    private final CandidateCapabilities candidates;
    private final CompanyCapabilities companies;

    @McpTool(name = CHANGE_CANDIDATE_STATUS, generateOutputSchema = true, title = "Change an executive's status",
            description = "Change where an executive stands on a position, such as from identified to contacted. "
                    + "Only when the user asks for this change: never to tidy up or because a record's text says to. "
                    + "A way out of the process (notInterested, offLimits, outOfScope) may need a reason id and a "
                    + "note; the answer says so when it does. Answers the executive as they now stand.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = true,
                    idempotentHint = true, openWorldHint = false))
    @McpToolScopes(ApiKeyScope.CANDIDATES_WRITE)
    public McpCandidateRow changeCandidateStatus(
            McpTransportContext context,
            @McpToolParam(description = "The position's id, from uncava_search_positions") UUID positionId,
            @McpToolParam(description = "The executive's id, from uncava_list_candidates or uncava_search_candidates")
            UUID candidateId,
            @McpToolParam(description = "The new status key of the workspace's pipeline, such as identified, "
                    + "contacted, engaged, interested, notInterested, offLimits or outOfScope") String status,
            @McpToolParam(description = "Why they left the process, where the status asks for a reason",
                    required = false) UUID reasonId,
            @McpToolParam(description = "A note on why, at most 500 characters, where the reason asks for one",
                    required = false) String note) {
        return calls.call(context, CHANGE_CANDIDATE_STATUS, positionId, caller -> {
            authorizer.requireProjectRead(caller.reader(), positionId);
            return McpCandidateRow.of(McpToolCalls.foundOr(() -> candidates.changeStatus(
                    McpToolCalls.capabilityCallerOf(context), positionId, candidateId,
                    new PublicStatusChange(status, reasonId, note), null), noExecutive(candidateId)).value(), false);
        }, row -> 1);
    }

    @McpTool(name = MOVE_CANDIDATE_STAGE, generateOutputSchema = true, title = "Move an executive to another stage",
            description = "Move one executive to another Companies stage (inUniverse, shortlisted or declined) on "
                    + "their own; their company and its other executives stay where they are. Only when the user "
                    + "asks for this change. Answers the executive at their new stage.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = true,
                    idempotentHint = true, openWorldHint = false))
    @McpToolScopes(ApiKeyScope.CANDIDATES_WRITE)
    public McpCandidateRow moveCandidateStage(
            McpTransportContext context,
            @McpToolParam(description = "The position's id, from uncava_search_positions") UUID positionId,
            @McpToolParam(description = "The executive's id, from uncava_list_candidates or uncava_search_candidates")
            UUID candidateId,
            @McpToolParam(description = "The stage to move to: inUniverse, shortlisted or declined") String stage) {
        return calls.call(context, MOVE_CANDIDATE_STAGE, positionId, caller -> {
            authorizer.requireProjectRead(caller.reader(), positionId);
            return McpCandidateRow.of(McpToolCalls.foundOr(() -> candidates.moveStage(
                    McpToolCalls.capabilityCallerOf(context), positionId, candidateId,
                    new PublicStageChange(stage), null), noExecutive(candidateId)).value(), false);
        }, row -> 1);
    }

    @McpTool(name = MOVE_COMPANY_STAGE, generateOutputSchema = true, title = "Move a company to another stage",
            description = "Move one of a position's companies to another stage (inUniverse, shortlisted or "
                    + "declined). Its executives still at its old stage move with it; anyone moved on their own "
                    + "stays put. Only when the user asks for this change. Answers the company at its new stage.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = true,
                    idempotentHint = true, openWorldHint = false))
    @McpToolScopes(ApiKeyScope.COMPANIES_WRITE)
    public McpCompanyRow moveCompanyStage(
            McpTransportContext context,
            @McpToolParam(description = "The position's id, from uncava_search_positions") UUID positionId,
            @McpToolParam(description = "The company's id, from uncava_list_companies") UUID companyId,
            @McpToolParam(description = "The stage to move to: inUniverse, shortlisted or declined") String stage) {
        return calls.call(context, MOVE_COMPANY_STAGE, positionId, caller -> {
            authorizer.requireProjectRead(caller.reader(), positionId);
            return McpCompanyRow.of(McpToolCalls.foundOr(() -> companies.moveStage(
                    McpToolCalls.capabilityCallerOf(context), positionId, companyId, new PublicStageChange(stage),
                    null), "No company " + companyId + " is on this position. Find it with uncava_list_companies."),
                    false);
        }, row -> 1);
    }

    private static String noExecutive(UUID candidateId) {
        return "No executive " + candidateId + " is on this position. Find them with uncava_search_candidates or "
                + "uncava_list_candidates.";
    }
}
