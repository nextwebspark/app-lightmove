package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

/** #1470: no AI shortlist or decline verdict is offered; the embedding demo beside it stays. */
@IntegrationTest
class CandidateLlmControllerIntegrationTest extends FlowTestSupport {

    @Test
    @DisplayName("the AI shortlist verdict is gone: a signed-in caller finds no such route")
    void theShortlistVerdictIsNotFound() throws Exception {
        String token = verifiedUser("Alok Kumar", "alok@" + domain);

        MvcResult result = mvc.perform(post("/api/v1/llm/shortlist")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"jobBrief":"Chief Financial Officer","candidateProfile":"Ten years as a CFO."}
                                """))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(codeOf(result)).isEqualTo("NOT_FOUND");
    }

    @Test
    @DisplayName("the embedding call still answers")
    void theEmbeddingCallStays() throws Exception {
        String token = verifiedUser("Alok Kumar", "alok@" + domain);

        MvcResult result = mvc.perform(post("/api/v1/llm/embed")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Chief Financial Officer\"}"))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(result).get("dimensions").asInt()).isPositive();
    }
}
