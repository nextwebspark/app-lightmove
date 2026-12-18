package app.lightmove.api.assistant.tool;

import app.lightmove.api.universe.constant.UniverseToolDescriptions;
import app.lightmove.api.universe.model.AdjacentIndustries;
import app.lightmove.api.universe.service.SectorToolkit;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** The assistant's door to {@link SectorToolkit}: its adjacency read, offered as a tool. */
@Component
@RequiredArgsConstructor
public class SectorTools {

    private final SectorToolkit sectors;

    @Tool(description = UniverseToolDescriptions.ADJACENT_INDUSTRIES)
    public AdjacentIndustries adjacentIndustries(
            @ToolParam(description = "Industry, spelled as describeMarket reports it") String industry,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        return sectors.adjacentIndustries(context.universe(), industry, context.recorder());
    }
}
