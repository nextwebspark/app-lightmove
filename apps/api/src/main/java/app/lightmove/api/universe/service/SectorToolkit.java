package app.lightmove.api.universe.service;

import app.lightmove.api.strategy.service.IndustryAdjacency;
import app.lightmove.api.universe.model.AdjacentIndustries;
import app.lightmove.api.universe.model.UniverseToolContext;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Which sectors sit beside the one a search is looking at — the Strategy panel's adjacency list. */
@Service
@RequiredArgsConstructor
public class SectorToolkit {

    private final IndustryAdjacency adjacency;

    public AdjacentIndustries adjacentIndustries(UniverseToolContext context, String industry,
                                                 UniverseToolListener listener) {
        String asked = industry == null ? "" : industry.strip();
        int step = listener.startStep("Finding sectors next to " + asked);
        List<String> adjacent = adjacency.neighboursOf(asked);
        listener.finishStep(step, adjacent.isEmpty() ? "None listed" : adjacent.size() + " adjacent");
        return new AdjacentIndustries(asked, adjacent);
    }
}
