package app.lightmove.api.assistant.tool;

import app.lightmove.api.universe.constant.UniverseToolDescriptions;
import app.lightmove.api.universe.model.NamedCompanies;
import app.lightmove.api.universe.model.NamedCompanyRequest;
import app.lightmove.api.universe.service.NamedCompanyToolkit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** The assistant's door to {@link NamedCompanyToolkit}: its name lookup, offered as a tool once per answer. */
@Component
@RequiredArgsConstructor
public class NamedCompanyTools {

    private final NamedCompanyToolkit names;

    @Tool(description = UniverseToolDescriptions.LOOK_UP_COMPANIES_BY_NAME)
    public NamedCompanies lookUpCompaniesByName(
            @ToolParam(description = "Companies, at most ten") List<NamedCompanyRequest> companies,
            @ToolParam(description = "Country the companies operate in") String country,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        TurnRecorder recorder = context.recorder();
        if (!recorder.startNameLookup()) {
            return new NamedCompanies(List.of(), "Names were already looked up in this answer; use those results.");
        }
        return names.lookUpCompaniesByName(context.universe(), companies, country, recorder);
    }
}
