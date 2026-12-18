package app.lightmove.api.assistant.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.lightmove.api.core.capability.CapabilitySurface;
import app.lightmove.api.universe.model.CompanyMatches;
import app.lightmove.api.universe.model.MarketShape;
import app.lightmove.api.universe.model.UniverseToolContext;
import app.lightmove.api.universe.service.CompanySearchToolkit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;

/** That both search tools hand the toolkit the ask's own context and recorder, and answer what it answered. */
class CompanySearchToolsTest {

    private final CompanySearchToolkit search = mock(CompanySearchToolkit.class);
    private final TurnRecorder recorder = new TurnRecorder(step -> { });
    private final AssistantToolContext context = new AssistantToolContext(UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), recorder);
    private final ArgumentCaptor<UniverseToolContext> universe = ArgumentCaptor.forClass(UniverseToolContext.class);

    @Test
    @DisplayName("a search hands the toolkit what the model asked and the ask's recorder, and answers its matches")
    void searchesThroughTheToolkit() {
        List<String> countries = List.of("UAE");
        List<String> industries = List.of("retail");
        CompanyMatches answer = CompanyMatches.of(342, 25, List.of());
        when(search.searchCompanyUniverse(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(answer);

        CompanyMatches matches = new CompanySearchTools(search).searchCompanyUniverse(countries, industries, "solar",
                "ACWA", 500L, 5_000L, new ToolContext(context.asMap()));

        assertThat(matches).isSameAs(answer);
        verify(search).searchCompanyUniverse(universe.capture(), same(countries), same(industries), eq("solar"),
                eq("ACWA"), eq(500L), eq(5_000L), same(recorder));
        assertIsTheAsksOwn(universe.getValue());
    }

    @Test
    @DisplayName("the market's vocabulary is read with the ask's recorder, and answered as the toolkit read it")
    void describesTheMarketThroughTheToolkit() {
        MarketShape answer = new MarketShape(List.of(), List.of(), List.of(), List.of(), List.of());
        when(search.describeMarket(any(), any())).thenReturn(answer);

        MarketShape shape = new CompanySearchTools(search).describeMarket(new ToolContext(context.asMap()));

        assertThat(shape).isSameAs(answer);
        verify(search).describeMarket(universe.capture(), same(recorder));
        assertIsTheAsksOwn(universe.getValue());
    }

    private void assertIsTheAsksOwn(UniverseToolContext passed) {
        assertThat(passed.workspaceId()).isEqualTo(context.workspaceId());
        assertThat(passed.projectId()).isEqualTo(context.projectId());
        assertThat(passed.actingUserId()).isEqualTo(context.userId());
        assertThat(passed.caller()).isEqualTo(CapabilitySurface.ASSISTANT);
    }
}
