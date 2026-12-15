package app.lightmove.api.assistant.tool;

import app.lightmove.api.strategy.service.IndustryAdjacency;
import app.lightmove.api.universe.constant.UniverseToolDescriptions;
import app.lightmove.api.universe.model.AdjacentIndustries;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Which sectors sit beside the one a search is looking at — the Strategy panel's adjacency list. */
@Component
@RequiredArgsConstructor
public class SectorTools {

    private final IndustryAdjacency adjacency;

    @Tool(description = UniverseToolDescriptions.ADJACENT_INDUSTRIES)
    public AdjacentIndustries adjacentIndustries(
            @ToolParam(description = "Industry, spelled as describeMarket reports it") String industry,
            ToolContext toolContext) {
        TurnRecorder recorder = AssistantToolContext.from(toolContext).recorder();
        String asked = industry == null ? "" : industry.strip();
        int step = recorder.startStep("Finding sectors next to " + asked);
        List<String> adjacent = adjacency.neighboursOf(asked);
        recorder.finishStep(step, adjacent.isEmpty() ? "None listed" : adjacent.size() + " adjacent");
        return new AdjacentIndustries(asked, adjacent);
    }
}
