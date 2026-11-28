package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

/**
 * What an executive expects of a move (V249): saved with the rest of the Compensation section, read back by both
 * drawers, refused where the drawer would never send it, and never handed to a client seat.
 */
@IntegrationTest
class MoveExpectationsIntegrationTest extends PipelineFlowSupport {

    private String position;

    @BeforeEach
    void setUp() throws Exception {
        firm("Expectations Firm");
        position = mandate("Chief Financial Officer");
    }

    @Test
    @DisplayName("the Compensation save keeps what they expect beside the package, and both drawers read it back")
    void expectationsRoundTripOnBothDrawers() throws Exception {
        JsonNode filed = add(position, """
                {"fullName":"Fatima Al Mazrouei",
                 "compensation":{"currency":"AED","baseSalary":1500000,"noticePeriod":"3 months"}}""");

        save(filed.get("id").asText(), """
                {"fullName":"Fatima Al Mazrouei",
                 "compensation":{"currency":"AED","baseSalary":1500000,"noticePeriod":"3 months",
                                 "expectations":{"expectedBaseSalary":1700000,"expectedTotalPackage":4000000,
                                                 "expectedPackageNote":" Wants the LTIP to carry over ",
                                                 "availableFrom":"Jan 2027","mobility":"region",
                                                 "mobilityNote":"GCC; family stays in Abu Dhabi"}}}""");

        JsonNode onPosition = read(admin, filed.get("id").asText()).get("compensation");
        JsonNode onRecord = body(mvc.perform(get("/api/v1/candidates/" + filed.get("personId").asText())
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn()).get("compensation");
        for (JsonNode compensation : List.of(onPosition, onRecord)) {
            assertThat(compensation.get("baseSalary").asLong()).isEqualTo(1_500_000L);
            assertThat(compensation.get("noticePeriod").asText()).isEqualTo("3 months");
            JsonNode expectations = compensation.get("expectations");
            assertThat(expectations.get("expectedBaseSalary").asLong()).isEqualTo(1_700_000L);
            assertThat(expectations.get("expectedTotalPackage").asLong()).isEqualTo(4_000_000L);
            assertThat(expectations.get("expectedPackageNote").asText()).isEqualTo("Wants the LTIP to carry over");
            assertThat(expectations.get("availableFrom").asText()).isEqualTo("Jan 2027");
            assertThat(expectations.get("mobility").asText()).isEqualTo("region");
            assertThat(expectations.get("mobilityNote").asText()).isEqualTo("GCC; family stays in Abu Dhabi");
        }
    }

    @Test
    @DisplayName("a nought is kept as stated, and a save without them clears them, a blank mobility not established")
    void aSaveWithoutThemClearsThem() throws Exception {
        JsonNode filed = add(position, """
                {"fullName":"Omar Haddad",
                 "compensation":{"currency":"AED","expectations":{"expectedTotalPackage":0,"mobility":"none",
                                                                  "availableFrom":"Immediately"}}}""");
        assertThat(filed.at("/compensation/expectations/expectedTotalPackage").isNumber()).isTrue();
        assertThat(filed.at("/compensation/expectations/expectedTotalPackage").asLong()).isZero();
        assertThat(filed.at("/compensation/expectations/mobility").asText()).isEqualTo("none");

        save(filed.get("id").asText(), """
                {"fullName":"Omar Haddad",
                 "compensation":{"currency":"AED","expectations":{"mobility":"","availableFrom":" "}}}""");

        JsonNode compensation = read(admin, filed.get("id").asText()).get("compensation");
        assertThat(compensation.at("/expectations/expectedTotalPackage").isNull()).isTrue();
        assertThat(compensation.at("/expectations/mobility").isNull()).isTrue();
        assertThat(compensation.at("/expectations/availableFrom").isNull()).isTrue();
        assertThat(compensation.get("currency").asText()).isEqualTo("AED");
    }

    @Test
    @DisplayName("a negative expected figure, an over-long note and a mobility the drawer does not offer are refused")
    void outOfRangeValuesAreRefused() throws Exception {
        assertThat(refused("""
                {"expectedBaseSalary":-1}""").get("fieldErrors")
                .has("compensation.expectations.expectedBaseSalary")).isTrue();
        assertThat(refused("""
                {"expectedTotalPackage":-1}""").get("fieldErrors")
                .has("compensation.expectations.expectedTotalPackage")).isTrue();
        assertThat(refused("""
                {"mobilityNote":"%s"}""".formatted("x".repeat(201))).get("fieldErrors")
                .has("compensation.expectations.mobilityNote")).isTrue();
        assertThat(refused("""
                {"availableFrom":"%s"}""".formatted("x".repeat(61))).get("fieldErrors")
                .has("compensation.expectations.availableFrom")).isTrue();

        JsonNode unoffered = refused("""
                {"mobility":"anywhere"}""");
        assertThat(unoffered.get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(unoffered.get("detail").asText()).isEqualTo("That is not a valid mobility");
    }

    @Test
    @DisplayName("a client seat reads the package but never what a move would take, on the list, the drawer or the map")
    void aClientSeatIsNeverHandedTheExpectations() throws Exception {
        String company = capture(position, "ACWA Power");
        String filed = add(position, """
                {"triageCompanyId":"%s","fullName":"Fatima Al Mazrouei",
                 "compensation":{"currency":"AED","baseSalary":1500000,
                                 "expectations":{"expectedTotalPackage":4000000,
                                                 "expectedPackageNote":"Wants the LTIP to carry over",
                                                 "mobility":"region","mobilityNote":"Family stays in Abu Dhabi"}}}"""
                .formatted(company)).get("id").asText();
        String client = clientOn(position);

        JsonNode listed = body(mvc.perform(get(candidatesUrl(position)).header("Authorization", "Bearer " + client))
                .andExpect(status().isOk())
                .andReturn()).at("/candidates/0/compensation");
        JsonNode opened = read(client, filed).get("compensation");
        for (JsonNode compensation : List.of(listed, opened)) {
            assertThat(compensation.get("baseSalary").asLong()).isEqualTo(1_500_000L);
            assertThat(compensation.get("expectations").isNull()).isTrue();
        }
        assertThat(mvc.perform(get("/api/v1/projects/" + position + "/talent-map")
                        .header("Authorization", "Bearer " + client))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString())
                .contains("Fatima Al Mazrouei")
                .doesNotContain("4000000", "Wants the LTIP", "Family stays in Abu Dhabi");
        assertThat(read(admin, filed).at("/compensation/expectations/expectedTotalPackage").asLong())
                .isEqualTo(4_000_000L);
    }

    private JsonNode refused(String expectations) throws Exception {
        return body(mvc.perform(post(candidatesUrl(position))
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Lina Said","compensation":{"expectations":%s}}"""
                                .formatted(expectations)))
                .andExpect(status().isBadRequest())
                .andReturn());
    }

    private void save(String candidateId, String candidate) throws Exception {
        mvc.perform(put(candidatesUrl(position) + "/" + candidateId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(candidate))
                .andExpect(status().isOk());
    }

    private JsonNode read(String token, String candidateId) throws Exception {
        return body(mvc.perform(get(candidatesUrl(position) + "/" + candidateId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn());
    }
}
