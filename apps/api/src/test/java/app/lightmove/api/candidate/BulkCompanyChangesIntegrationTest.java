package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import app.lightmove.api.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * The companies ticked on a stage page, removed or moved in one go: each as its own row's action would take it, the
 * whole batch refused while it would take people nobody was warned about, and a company gone meanwhile skipped
 * rather than failing the rest.
 */
@IntegrationTest
class BulkCompanyChangesIntegrationTest extends PipelineFlowSupport {

    @Test
    @DisplayName("ticked companies leave with everyone mapped at them, and the people stay in the pool")
    void removingTickedCompaniesTakesTheirExecutives() throws Exception {
        firm("Bulk Removal Firm");
        String projectId = mandate("Head of Retail");
        String spinneys = capture(projectId, "Spinneys Group");
        String majid = capture(projectId, "Majid Al Futtaim");
        String kept = capture(projectId, "Lulu Group");
        JsonNode weiLing = executive(projectId, spinneys, "Wei Ling Tan");
        executive(projectId, majid, "Omar Haddad");
        executive(projectId, kept, "Rania Saleh");
        MvcResult counted = write(admin, "POST", bulkUrl(projectId) + "/executive-count", """
                {"triageCompanyIds":["%s","%s"]}""".formatted(spinneys, majid));
        assertThat(body(counted).get("executives").asLong()).isEqualTo(2);

        MvcResult removed = removeTicked(projectId, List.of(spinneys, majid), 2);

        assertThat(removed.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(removed).get("removed").asInt()).isEqualTo(2);
        assertThat(body(removed).get("executivesRemoved").asLong()).isEqualTo(2);
        assertThat(companiesOf(projectId)).containsExactly(kept);
        assertThat(everyoneOn(projectId).get("totalCount").asInt()).isEqualTo(1);
        assertThat(db.queryForObject("select count(*) from app_lm_person where id = ?::uuid", Integer.class,
                weiLing.get("personId").asText())).isEqualTo(1);
        assertThat(db.queryForObject("""
                select count(*) from app_lm_audit_event where event_type = 'TRIAGE_COMPANY_REMOVED' and target_id = ?""",
                Integer.class, projectId)).isEqualTo(2);
    }

    @Test
    @DisplayName("a batch warned about fewer executives than are mapped across it is refused, and removes nothing")
    void refusesABatchWarnedAboutTooFew() throws Exception {
        firm("Bulk Too Few Firm");
        String projectId = mandate("Head of Retail");
        String spinneys = capture(projectId, "Spinneys Group");
        String majid = capture(projectId, "Majid Al Futtaim");
        executive(projectId, spinneys, "Wei Ling Tan");
        executive(projectId, majid, "Omar Haddad");

        MvcResult refused = removeTicked(projectId, List.of(spinneys, majid), 1);

        assertThat(refused.getResponse().getStatus()).isEqualTo(409);
        assertThat(codeOf(refused)).isEqualTo("TRIAGE_COMPANY_HAS_EXECUTIVES");
        assertThat(companiesOf(projectId)).containsExactlyInAnyOrder(spinneys, majid);
        assertThat(everyoneOn(projectId).get("totalCount").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("another position's company in the batch is skipped, never removed")
    void anotherPositionsCompanyIsSkipped() throws Exception {
        firm("Bulk Scope Firm");
        String projectId = mandate("Head of Retail");
        String otherProjectId = mandate("Chief Financial Officer");
        String spinneys = capture(projectId, "Spinneys Group");
        String elsewhere = capture(otherProjectId, "Spinneys Group");

        MvcResult removed = removeTicked(projectId, List.of(spinneys, elsewhere), 0);

        assertThat(body(removed).get("removed").asInt()).isEqualTo(1);
        assertThat(body(removed).get("skipped").asInt()).isEqualTo(1);
        assertThat(companiesOf(otherProjectId)).containsExactly(elsewhere);
    }

    @Test
    @DisplayName("more companies than one change may take are refused, and nothing moves")
    void refusesAnOversizedBatch() throws Exception {
        firm("Bulk Oversized Firm");
        String projectId = mandate("Head of Retail");
        List<String> ticked = new ArrayList<>();
        for (int index = 0; index < 6; index++) {
            ticked.add(capture(projectId, "Company " + index));
        }

        MvcResult refused = moveTicked(projectId, "declined", ticked);

        assertThat(refused.getResponse().getStatus()).isEqualTo(409);
        assertThat(codeOf(refused)).isEqualTo("TRIAGE_BULK_SCOPE_TOO_LARGE");
        assertThat(db.queryForObject("""
                select count(*) from app_lm_project_triage_company where project_id = ?::uuid and status = 'DECLINED'""",
                Integer.class, projectId)).isZero();
        assertThat(codeOf(removeTicked(projectId, ticked, 0))).isEqualTo("TRIAGE_BULK_SCOPE_TOO_LARGE");
        assertThat(companiesOf(projectId)).hasSize(6);
    }

    @Test
    @DisplayName("declining ticked companies takes everyone the count named, and the Undo sends back exactly who it was given")
    void decliningTickedCompaniesTakesEveryoneCounted() throws Exception {
        firm("Bulk Decline Firm");
        String projectId = mandate("Head of Retail");
        String spinneys = capture(projectId, "Spinneys Group");
        String majid = capture(projectId, "Majid Al Futtaim");
        String weiLing = executive(projectId, spinneys, "Wei Ling Tan").get("id").asText();
        String omar = executive(projectId, spinneys, "Omar Haddad").get("id").asText();
        assertThat(body(write(admin, "POST", bulkUrl(projectId) + "/executive-count", """
                {"triageCompanyIds":["%s","%s"]}""".formatted(spinneys, majid))).get("executives").asLong())
                .isEqualTo(2);

        MvcResult declined = moveTicked(projectId, "declined", List.of(spinneys, majid));

        assertThat(declined.getResponse().getStatus()).isEqualTo(200);
        JsonNode moved = body(declined).get("moved");
        assertThat(moved).hasSize(2);
        JsonNode spinneysMove = moveOf(moved, spinneys);
        assertThat(spinneysMove.get("from").asText()).isEqualTo("inUniverse");
        assertThat(spinneysMove.get("executiveIds")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder(weiLing, omar);
        assertThat(triageStatusOf(weiLing)).isEqualTo("DECLINED");
        assertThat(triageStatusOf(omar)).isEqualTo("DECLINED");

        MvcResult undone = write(admin, "POST", bulkUrl(projectId) + "/stage", """
                {"status":"inUniverse","companies":[
                  {"triageCompanyId":"%s","executiveIds":["%s"]},
                  {"triageCompanyId":"%s","executiveIds":[]}]}""".formatted(spinneys, weiLing, majid));

        assertThat(undone.getResponse().getStatus()).isEqualTo(200);
        assertThat(companyStatus(spinneys)).isEqualTo("IN_UNIVERSE");
        assertThat(companyStatus(majid)).isEqualTo("IN_UNIVERSE");
        assertThat(triageStatusOf(weiLing)).isEqualTo("IN_UNIVERSE");
        assertThat(triageStatusOf(omar)).isEqualTo("DECLINED");
    }

    @Test
    @DisplayName("any other move takes only the people still where the company stood, so someone moved alone stays")
    void otherMovesLeaveSomeoneMovedAlone() throws Exception {
        firm("Bulk Shortlist Firm");
        String projectId = mandate("Head of Retail");
        String spinneys = capture(projectId, "Spinneys Group");
        String weiLing = executive(projectId, spinneys, "Wei Ling Tan").get("id").asText();
        String omar = executive(projectId, spinneys, "Omar Haddad").get("id").asText();
        assertThat(write(admin, "PUT", candidatesUrl(projectId) + "/" + omar + "/triage-status", """
                {"status":"declined"}""").getResponse().getStatus()).isEqualTo(200);

        MvcResult shortlisted = moveTicked(projectId, "shortlisted", List.of(spinneys));

        assertThat(moveOf(body(shortlisted).get("moved"), spinneys).get("executiveIds")).extracting(JsonNode::asText)
                .containsExactly(weiLing);
        assertThat(triageStatusOf(weiLing)).isEqualTo("SHORTLISTED");
        assertThat(triageStatusOf(omar)).isEqualTo("DECLINED");
    }

    @Test
    @DisplayName("a company already at the stage is skipped, and an unknown stage is refused")
    void movesOnlyWhatChanges() throws Exception {
        firm("Bulk Skip Firm");
        String projectId = mandate("Head of Retail");
        String spinneys = capture(projectId, "Spinneys Group");

        MvcResult unchanged = moveTicked(projectId, "inUniverse", List.of(spinneys));

        assertThat(body(unchanged).get("moved")).isEmpty();
        assertThat(body(unchanged).get("skipped").asInt()).isEqualTo(1);
        assertThat(moveTicked(projectId, "nowhere", List.of(spinneys)).getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("a client seat can neither remove nor move ticked companies")
    void aClientSeatChangesNothing() throws Exception {
        firm("Bulk Client Firm");
        String projectId = mandate("Head of Retail");
        String spinneys = capture(projectId, "Spinneys Group");
        String client = clientOn(projectId);

        assertThat(write(client, "POST", bulkUrl(projectId) + "/remove", """
                {"triageCompanyIds":["%s"],"expectedExecutives":0}""".formatted(spinneys))
                .getResponse().getStatus()).isEqualTo(403);
        assertThat(write(client, "POST", bulkUrl(projectId) + "/stage", """
                {"status":"declined","companies":[{"triageCompanyId":"%s"}]}""".formatted(spinneys))
                .getResponse().getStatus()).isEqualTo(403);
        assertThat(companyStatus(spinneys)).isEqualTo("IN_UNIVERSE");
    }

    private JsonNode executive(String projectId, String companyId, String fullName) throws Exception {
        return add(projectId, """
                {"triageCompanyId":"%s","fullName":"%s"}""".formatted(companyId, fullName));
    }

    private MvcResult removeTicked(String projectId, List<String> companyIds, long expectedExecutives)
            throws Exception {
        return write(admin, "POST", bulkUrl(projectId) + "/remove", """
                {"triageCompanyIds":[%s],"expectedExecutives":%d}""".formatted(quoted(companyIds), expectedExecutives));
    }

    private MvcResult moveTicked(String projectId, String status, List<String> companyIds) throws Exception {
        String companies = String.join(",", companyIds.stream()
                .map(id -> "{\"triageCompanyId\":\"%s\"}".formatted(id))
                .toList());
        return write(admin, "POST", bulkUrl(projectId) + "/stage", """
                {"status":"%s","companies":[%s]}""".formatted(status, companies));
    }

    private static String quoted(List<String> ids) {
        return String.join(",", ids.stream().map(id -> "\"" + id + "\"").toList());
    }

    private static String bulkUrl(String projectId) {
        return "/api/v1/projects/" + projectId + "/triage/bulk";
    }

    private static JsonNode moveOf(JsonNode moved, String companyId) {
        for (JsonNode move : moved) {
            if (move.get("triageCompanyId").asText().equals(companyId)) {
                return move;
            }
        }
        throw new AssertionError("no move of " + companyId + " in " + moved);
    }

    private List<String> companiesOf(String projectId) {
        return db.queryForList("select id::text from app_lm_project_triage_company where project_id = ?::uuid",
                String.class, projectId);
    }

    private String companyStatus(String companyId) {
        return db.queryForObject("select status from app_lm_project_triage_company where id = ?::uuid",
                String.class, companyId);
    }

    private String triageStatusOf(String candidateId) {
        return db.queryForObject("select triage_status from app_lm_project_candidate where id = ?::uuid",
                String.class, candidateId);
    }

    private JsonNode everyoneOn(String projectId) throws Exception {
        return body(mvc.perform(get(candidatesUrl(projectId)).header("Authorization", "Bearer " + admin))
                .andReturn());
    }
}
