package app.lightmove.api.assistant.tool;

import app.lightmove.api.universe.constant.UniverseToolDescriptions;
import app.lightmove.api.universe.model.CompaniesByActivity;
import app.lightmove.api.universe.model.CompanyCandidates;
import app.lightmove.api.universe.model.SimilarCompanies;
import app.lightmove.api.universe.service.CompanyDiscoveryToolkit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** The assistant's door to {@link CompanyDiscoveryToolkit}: its company discovery, offered as tools. */
@Component
@RequiredArgsConstructor
public class CompanyDiscoveryTools {

    private final CompanyDiscoveryToolkit discovery;

    @Tool(description = UniverseToolDescriptions.IDENTIFY_COMPANY)
    public CompanyCandidates identifyCompany(
            @ToolParam(description = "The company's name as the consultant wrote it") String name,
            @ToolParam(required = false, description = "The country it is in, when the consultant said or the brief does")
            String country,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        return discovery.identifyCompany(context.universe(), name, country, context.recorder());
    }

    @Tool(description = UniverseToolDescriptions.FIND_SIMILAR_COMPANIES)
    public SimilarCompanies findSimilarCompanies(
            @ToolParam(description = "The apolloAccountId, or else the linkedinSlug, identifyCompany returned")
            String companyId,
            @ToolParam(required = false, description = "Countries to look in; the company's own country when omitted")
            List<String> countries,
            @ToolParam(required = false, description = "How many companies to find; 10 when omitted, at most 25")
            Integer count,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        return discovery.findSimilarCompanies(context.universe(), companyId, countries, count, context.recorder())
                .orElseGet(() -> SimilarCompanies.refused("No company has that id. Call identifyCompany and pass the "
                        + "apolloAccountId or linkedinSlug it returns."));
    }

    @Tool(description = UniverseToolDescriptions.SEARCH_COMPANIES_BY_ACTIVITY)
    public CompaniesByActivity searchCompaniesByActivity(
            @ToolParam(description = "One to four single words for what the companies do") List<String> words,
            @ToolParam(required = false, description = "Countries; at most five") List<String> countries,
            @ToolParam(required = false, description = "Industries, only when the consultant named a sector; at most five")
            List<String> industries,
            @ToolParam(required = false, description = "Fewest employees") Long minEmployees,
            @ToolParam(required = false, description = "Most employees") Long maxEmployees,
            @ToolParam(required = false, description = "How many companies to find; 10 when omitted, at most 25")
            Integer count,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        return discovery.searchCompaniesByActivity(context.universe(), words, countries, industries, minEmployees,
                maxEmployees, count, context.recorder());
    }
}
