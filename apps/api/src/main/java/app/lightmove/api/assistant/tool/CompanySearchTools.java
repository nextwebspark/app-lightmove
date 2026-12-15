package app.lightmove.api.assistant.tool;

import app.lightmove.api.universe.constant.UniverseToolDescriptions;
import app.lightmove.api.universe.model.CompanyMatches;
import app.lightmove.api.universe.model.MarketShape;
import app.lightmove.api.universe.service.CompanySearchToolkit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** The assistant's door to {@link CompanySearchToolkit}: its two reads of the company universe, offered as tools. */
@Component
@RequiredArgsConstructor
public class CompanySearchTools {

    private final CompanySearchToolkit search;

    @Tool(description = UniverseToolDescriptions.SEARCH_COMPANY_UNIVERSE)
    public CompanyMatches searchCompanyUniverse(
            @ToolParam(required = false, description = "Countries; at most five")
            List<String> countries,
            @ToolParam(required = false, description = "Industries; at most five")
            List<String> industries,
            @ToolParam(required = false, description = "A word the company describes itself with")
            String keyword,
            @ToolParam(required = false, description = "All or part of a company name") String companyName,
            @ToolParam(required = false, description = "Fewest employees") Long minEmployees,
            @ToolParam(required = false, description = "Most employees") Long maxEmployees,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        return search.searchCompanyUniverse(context.universe(), countries, industries, keyword, companyName,
                minEmployees, maxEmployees, context.recorder());
    }

    @Tool(description = UniverseToolDescriptions.DESCRIBE_MARKET)
    public MarketShape describeMarket(ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        return search.describeMarket(context.universe(), context.recorder());
    }
}
