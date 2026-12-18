package app.lightmove.api.assistant.tool;

import app.lightmove.api.candidate.model.CandidateDossier;
import app.lightmove.api.universe.constant.UniverseToolDescriptions;
import app.lightmove.api.universe.model.MappedExecutives;
import app.lightmove.api.universe.model.UnmappedCompanies;
import app.lightmove.api.universe.service.MappedExecutiveToolkit;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** The assistant's door to {@link MappedExecutiveToolkit}: its mapped-executive reads, offered as tools. */
@Component
@RequiredArgsConstructor
public class CandidateTools {

    /** The built-in status keys every workspace holds — a literal, since an annotation takes nothing else. */
    static final String STATUSES = "identified, contacted, engaged, interested, notInterested, offLimits, outOfScope";

    private final MappedExecutiveToolkit executives;

    @Tool(description = UniverseToolDescriptions.LIST_MAPPED_EXECUTIVES)
    public MappedExecutives listMappedExecutives(
            @ToolParam(required = false, description = "All or part of the company name they are mapped at")
            String companyName,
            @ToolParam(required = false, description = "All or part of the executive's name")
            String executiveName,
            @ToolParam(required = false, description = "Their status key on this mandate, such as: " + STATUSES
                    + ", or one the workspace added")
            String status,
            @ToolParam(required = false, description = "Page, from 0") Integer page,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        return executives.listMappedExecutives(context.universe(), companyName, executiveName, status, page,
                context.recorder());
    }

    @Tool(description = UniverseToolDescriptions.READ_EXECUTIVE_PROFILE)
    public CandidateDossier readExecutiveProfile(
            @ToolParam(description = "The candidateId from listMappedExecutives") String candidateId,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        return executives.readExecutiveProfile(context.universe(), candidateId, context.recorder()).orElse(null);
    }

    @Tool(description = UniverseToolDescriptions.COMPANIES_WITHOUT_EXECUTIVES)
    public UnmappedCompanies companiesWithoutExecutives(ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        return executives.companiesWithoutExecutives(context.universe(), context.recorder());
    }
}
