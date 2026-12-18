package app.lightmove.api.assistant.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.lightmove.api.core.capability.CapabilitySurface;
import app.lightmove.api.universe.model.CompaniesByActivity;
import app.lightmove.api.universe.model.CompanyCandidates;
import app.lightmove.api.universe.model.SimilarCompanies;
import app.lightmove.api.universe.model.UniverseToolContext;
import app.lightmove.api.universe.service.CompanyDiscoveryToolkit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;

/** That the discovery tools hand the toolkit the ask's own context and recorder, and refuse an id nobody has. */
class CompanyDiscoveryToolsTest {

    private final CompanyDiscoveryToolkit discovery = mock(CompanyDiscoveryToolkit.class);
    private final TurnRecorder recorder = new TurnRecorder(step -> { });
    private final AssistantToolContext context = new AssistantToolContext(UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), recorder);
    private final ArgumentCaptor<UniverseToolContext> universe = ArgumentCaptor.forClass(UniverseToolContext.class);

    @Test
    @DisplayName("an id nobody has is refused with what to do instead, and no step is shown")
    void refusesAnUnknownAnchor() {
        when(discovery.findSimilarCompanies(any(), any(), any(), any(), any())).thenReturn(Optional.empty());

        SimilarCompanies similar = tools().findSimilarCompanies("nobody", null, null, toolContext());

        assertThat(similar.note()).isEqualTo("No company has that id. Call identifyCompany and pass the "
                + "apolloAccountId or linkedinSlug it returns.");
        assertThat(similar.anchor()).isNull();
        assertThat(recorder.steps()).isEmpty();
    }

    @Test
    @DisplayName("peers the toolkit found are answered as it found them")
    void findsPeersThroughTheToolkit() {
        List<String> countries = List.of("United Arab Emirates");
        SimilarCompanies answer = new SimilarCompanies(null, List.of(), List.of(), false, 7, null);
        when(discovery.findSimilarCompanies(any(), any(), any(), any(), any())).thenReturn(Optional.of(answer));

        SimilarCompanies similar = tools().findSimilarCompanies("seddiqi", countries, 7, toolContext());

        assertThat(similar).isSameAs(answer);
        verify(discovery).findSimilarCompanies(universe.capture(), eq("seddiqi"), same(countries), eq(7),
                same(recorder));
        assertIsTheAsksOwn(universe.getValue());
    }

    @Test
    @DisplayName("a name is identified with what the model asked and the ask's recorder, unchanged")
    void identifiesThroughTheToolkit() {
        CompanyCandidates answer = CompanyCandidates.of(List.of());
        when(discovery.identifyCompany(any(), any(), any(), any())).thenReturn(answer);

        CompanyCandidates candidates = tools().identifyCompany(" Seddiqi ", "UAE", toolContext());

        assertThat(candidates).isSameAs(answer);
        verify(discovery).identifyCompany(universe.capture(), eq(" Seddiqi "), eq("UAE"), same(recorder));
        assertIsTheAsksOwn(universe.getValue());
    }

    @Test
    @DisplayName("a search by activity passes what the model asked and the ask's recorder through, unchanged")
    void searchesByActivityThroughTheToolkit() {
        List<String> words = List.of("watch", "distributor");
        List<String> countries = List.of("Qatar");
        List<String> industries = List.of("retail");
        CompaniesByActivity answer = new CompaniesByActivity(words, List.of(), false, 10);
        when(discovery.searchCompaniesByActivity(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(answer);

        CompaniesByActivity found = tools().searchCompaniesByActivity(words, countries, industries, 50L, 500L, 40,
                toolContext());

        assertThat(found).isSameAs(answer);
        verify(discovery).searchCompaniesByActivity(universe.capture(), same(words), same(countries),
                same(industries), eq(50L), eq(500L), eq(40), same(recorder));
        assertIsTheAsksOwn(universe.getValue());
    }

    private CompanyDiscoveryTools tools() {
        return new CompanyDiscoveryTools(discovery);
    }

    private ToolContext toolContext() {
        return new ToolContext(context.asMap());
    }

    private void assertIsTheAsksOwn(UniverseToolContext passed) {
        assertThat(passed.workspaceId()).isEqualTo(context.workspaceId());
        assertThat(passed.projectId()).isEqualTo(context.projectId());
        assertThat(passed.actingUserId()).isEqualTo(context.userId());
        assertThat(passed.caller()).isEqualTo(CapabilitySurface.ASSISTANT);
    }
}
