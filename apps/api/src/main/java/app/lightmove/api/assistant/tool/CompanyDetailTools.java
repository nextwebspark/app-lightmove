package app.lightmove.api.assistant.tool;

import app.lightmove.api.universe.constant.UniverseToolDescriptions;
import app.lightmove.api.universe.model.CompanyDetails;
import app.lightmove.api.universe.model.MandateCompanies;
import app.lightmove.api.universe.service.CompanyDetailToolkit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** The assistant's door to {@link CompanyDetailToolkit}: its company-detail reads, offered as tools. */
@Component
@RequiredArgsConstructor
public class CompanyDetailTools {

    private final CompanyDetailToolkit details;

    @Tool(description = UniverseToolDescriptions.READ_COMPANY_DETAILS)
    public CompanyDetails readCompanyDetails(
            @ToolParam(description = "The companies' keys, as the earlier rows give them") List<String> keys,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        TurnRecorder recorder = context.recorder();
        return details.readCompanyDetails(context.universe(), keys, recorder::proposablePages, recorder);
    }

    @Tool(description = UniverseToolDescriptions.LIST_MANDATE_COMPANIES)
    public MandateCompanies listMandateCompanies(
            @ToolParam(required = false, description = "inUniverse, shortlisted or declined; inUniverse when omitted")
            String stage,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        return details.listMandateCompanies(context.universe(), stage, context.recorder());
    }
}
