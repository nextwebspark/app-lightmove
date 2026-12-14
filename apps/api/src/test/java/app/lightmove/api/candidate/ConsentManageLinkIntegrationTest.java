package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.core.email.model.EmailMessage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * V280: the manage link a confirmation carries takes one answer as the request did — a yes to every role narrowed to
 * the role, or a no — never a wider yes, and still takes an older page's withdrawal per purpose for one release.
 */
@IntegrationTest
class ConsentManageLinkIntegrationTest extends PipelineFlowSupport {

    private static final Pattern PAGE_LINK = Pattern.compile("/privacy/([A-Za-z0-9_-]+)");
    private static final String TRACKING = """
            {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
             "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"legitimate_interest",
             "trackConsent":true,"keepOnFile":true,"keepOnFileMonths":24}""";
    private static final String NOOR = "noor.haddad@example.com";

    private String cfo;
    private String person;

    @BeforeEach
    void aPersonOnAPosition() throws Exception {
        firm("Consent Manage Firm");
        staff(put("/api/v1/workspace/candidate-privacy"), TRACKING).andExpect(status().isOk());
        cfo = mandate("Chief Financial Officer");
        person = add(cfo, """
                {"fullName":"Noor Haddad","linkedinUrl":"https://www.linkedin.com/in/noor-haddad/",
                 "emails":[{"value":"%s"}]}""".formatted(NOOR)).get("personId").asText();
    }

    @Test
    @DisplayName("a manage link names the answer in force and offers this role only or no, never a wider yes")
    void offersNarrowingOrNo() throws Exception {
        String manage = manageLinkAfter("all_roles");

        JsonNode page = page(manage);

        assertThat(page.get("purpose").asText()).isEqualTo("manage");
        assertThat(page.get("ask").asText()).isEqualTo("position");
        assertThat(page.get("choice").asText()).isEqualTo("all_roles");
        assertThat(texts(page.get("choices"))).containsExactly("this_role", "declined");
        assertThat(body(change(manage, "all_roles").andExpect(status().isBadRequest()).andReturn())
                .get("fieldErrors").has("choice")).isTrue();
        assertThat(body(change(manage, "none").andExpect(status().isBadRequest()).andReturn())
                .get("fieldErrors").has("choice")).isTrue();
        assertThat(statusOf("KEEP_ON_FILE")).isEqualTo("GIVEN");
    }

    @Test
    @DisplayName("this role only withdraws keeping them on file, keeps the position, and confirms by email")
    void narrowsToThisRole() throws Exception {
        String manage = manageLinkAfter("all_roles");
        email.clear();

        change(manage, "this_role").andExpect(status().isNoContent());

        assertThat(statusOf("KEEP_ON_FILE")).isEqualTo("WITHDRAWN");
        assertThat(statusOf("MANDATE")).isEqualTo("GIVEN");
        assertThat(db.queryForList("select e.status || '|' || e.via from app_lm_person_consent_event e"
                + " join app_lm_person_privacy_link l on l.id = e.link_id where e.person_id = ?::uuid"
                + " and e.action = 'ANSWERED' and l.purpose = 'MANAGE'", String.class, person))
                .as("proved by the page it was changed on").containsExactly("WITHDRAWN|PAGE");
        assertThat(db.queryForObject("select do_not_contact from app_lm_person where id = ?::uuid", Boolean.class,
                person)).isFalse();
        assertThat(db.queryForList("select (metadata ->> 'choice') || '|' || (metadata ->> 'ask')"
                + " from app_lm_audit_event where workspace_id = ?::uuid and event_type = 'PERSON_CONSENT_ANSWERED'"
                + " and actor_user_id is null", String.class, workspaceId))
                .containsExactlyInAnyOrder("all_roles|position", "this_role|position");
        assertThat(confirmation().textBody()).contains("Keep your details on file for future roles: Withdrawn");
        JsonNode page = page(manage);
        assertThat(page.get("choice").asText()).isEqualTo("this_role");
        assertThat(texts(page.get("choices"))).containsExactly("declined");
    }

    @Test
    @DisplayName("no on a manage link is their objection: every yes withdrawn, every client loses them, nobody emails")
    void noIsTheirObjection() throws Exception {
        String manage = manageLinkAfter("this_role");
        email.clear();

        change(manage, "declined").andExpect(status().isNoContent());

        assertThat(db.queryForObject("select do_not_contact_source from app_lm_person where id = ?::uuid",
                String.class, person)).isEqualTo("OBJECTED_ON_PRIVACY_PAGE");
        assertThat(statusOf("MANDATE")).isEqualTo("WITHDRAWN");
        assertThat(db.queryForList("select client_hidden_reason from app_lm_project_candidate"
                + " where person_id = ?::uuid", String.class, person)).containsExactly("OBJECTED");
        JsonNode page = page(manage);
        assertThat(page.get("choice").isNull()).as("nothing left in force").isTrue();
        assertThat(texts(page.get("choices"))).isEmpty();
        assertThat(page.get("consents").isEmpty()).isTrue();
        assertThat(body(change(manage, "declined").andExpect(status().isBadRequest()).andReturn())
                .get("fieldErrors").has("choice")).isTrue();
        Awaitility.await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).until(() -> email.sent()
                .stream().noneMatch(message -> message.subject().startsWith("Your answer")));
    }

    @Test
    @DisplayName("an older page's withdrawal per purpose is still taken on a manage link")
    void olderWithdrawalStillTaken() throws Exception {
        String manage = manageLinkAfter("all_roles");
        String keepOnFile = null;
        for (JsonNode consent : page(manage).get("consents")) {
            if ("keep_on_file".equals(consent.get("purpose").asText())) {
                keepOnFile = consent.get("id").asText();
            }
        }

        mvc.perform(post("/api/v1/privacy/links/" + manage + "/consents").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"answers":[{"consentId":"%s","answer":"withdrawn"}]}""".formatted(keepOnFile)))
                .andExpect(status().isNoContent());

        assertThat(statusOf("KEEP_ON_FILE")).isEqualTo("WITHDRAWN");
        assertThat(statusOf("MANDATE")).isEqualTo("GIVEN");
    }

    /** Asked about the role, answered on the request page; the confirmation carries the manage link. */
    private String manageLinkAfter(String choice) throws Exception {
        staff(post("/api/v1/candidates/" + person + "/consent-requests"), """
                {"projectId":"%s"}""".formatted(cfo)).andExpect(status().isOk());
        String request = tokenOf(emailTo(NOOR));
        change(request, choice).andExpect(status().isNoContent());
        return tokenOf(confirmation());
    }

    private ResultActions change(String token, String choice) throws Exception {
        return mvc.perform(post("/api/v1/privacy/links/" + token + "/consents")
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"choice":"%s"}""".formatted(choice)));
    }

    private JsonNode page(String token) throws Exception {
        return body(mvc.perform(get("/api/v1/privacy/links/" + token)).andExpect(status().isOk()).andReturn());
    }

    private String statusOf(String purpose) {
        return db.queryForObject("select status from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = ?", String.class, person, purpose);
    }

    private EmailMessage confirmation() {
        return Awaitility.await().atMost(Duration.ofSeconds(10))
                .until(() -> email.sent().stream().filter(message -> NOOR.equalsIgnoreCase(message.to()))
                        .filter(message -> message.subject().startsWith("Your answer")).findFirst(),
                        Optional::isPresent)
                .orElseThrow();
    }

    private EmailMessage emailTo(String address) {
        return Awaitility.await().atMost(Duration.ofSeconds(10))
                .until(() -> email.sent().reversed().stream()
                        .filter(message -> address.equalsIgnoreCase(message.to())).findFirst(), Optional::isPresent)
                .orElseThrow();
    }

    private static String tokenOf(EmailMessage message) {
        Matcher matcher = PAGE_LINK.matcher(message.textBody());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private static List<String> texts(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.asText()));
        return values;
    }

    private ResultActions staff(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
