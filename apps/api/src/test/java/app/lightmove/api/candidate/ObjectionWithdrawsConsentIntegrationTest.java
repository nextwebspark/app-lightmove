package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.core.email.model.EmailMessage;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Every door that stops contact is also a no to consent: a yes still standing is withdrawn with it, so an objector is
 * never held on a consent they took back. A Declined answer withdraws in its own words, once.
 */
@IntegrationTest
class ObjectionWithdrawsConsentIntegrationTest extends PipelineFlowSupport {

    private static final String TRACKING = """
            {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
             "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"legitimate_interest",
             "trackConsent":true,"keepOnFile":true,"keepOnFileMonths":24}""";
    private static final String ADDRESS = "noor.haddad@example.com";

    private String person;

    @BeforeEach
    void aPersonWhoSaidYes() throws Exception {
        firm("Objection Consent Firm");
        assertThat(write(admin, "PUT", "/api/v1/workspace/candidate-privacy", TRACKING).getResponse().getStatus())
                .isEqualTo(200);
        String cfo = mandate("Chief Financial Officer");
        person = add(cfo, """
                {"fullName":"Noor Haddad","linkedinUrl":"https://www.linkedin.com/in/noor-haddad/",
                 "emails":[{"value":"%s"}]}""".formatted(ADDRESS)).get("personId").asText();
        choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Happy to hear about any role."},"emailCopy":true}""")
                .andExpect(status().isOk());
        assertThat(keepOnFile("status")).isEqualTo("GIVEN");
    }

    @Test
    @DisplayName("the team's do not contact withdraws a standing yes, recorded by hand and counted on the audit")
    void theTeamsStopWithdrawsTheYes() throws Exception {
        mvc.perform(put("/api/v1/candidates/" + person + "/do-not-contact")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"doNotContact":true,"reason":"Asked us to stop"}"""))
                .andExpect(status().isOk());

        assertThat(keepOnFile("status")).isEqualTo("WITHDRAWN");
        assertThat(keepOnFile("answered_via")).isEqualTo("BY_HAND");
        assertThat(keepOnFile("answered_channel")).isNull();
        assertThat(withdrawalEvents()).containsExactly("RECORDED|BY_HAND");
        assertThat(db.queryForObject("select metadata ->> 'consentsWithdrawn' from app_lm_audit_event"
                + " where workspace_id = ?::uuid and event_type = 'PERSON_OBJECTION_RECORDED'", String.class,
                workspaceId)).isEqualTo("1");
    }

    @Test
    @DisplayName("an emailed one-click Unsubscribe, pressed after its link's date, withdraws the yes as their own")
    void anExpiredOneClickStillStopsAndWithdraws() throws Exception {
        EmailMessage confirmation = Awaitility.await().atMost(Duration.ofSeconds(10))
                .until(() -> email.sent().stream()
                        .filter(message -> ADDRESS.equalsIgnoreCase(message.to()))
                        .filter(message -> message.oneClickUnsubscribeUrl() != null).findFirst(),
                        Optional::isPresent)
                .orElseThrow();
        assertThat(confirmation.textBody()).contains("Stop emails from us: ");
        db.update("update app_lm_person_privacy_link set expires_at = now() - interval '1 minute'"
                + " where person_id = ?::uuid", UUID.fromString(person));

        String oneClick = confirmation.oneClickUnsubscribeUrl();
        mvc.perform(post(oneClick.substring(oneClick.indexOf("/api/v1/")))
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .content("List-Unsubscribe=One-Click"))
                .andExpect(status().isOk());

        assertThat(db.queryForObject("select do_not_contact_source from app_lm_person where id = ?::uuid",
                String.class, person)).isEqualTo("OPTED_OUT_BY_EMAIL");
        assertThat(keepOnFile("status")).isEqualTo("WITHDRAWN");
        assertThat(keepOnFile("answered_via")).isEqualTo("PAGE");
        assertThat(keepOnFile("answered_channel")).isEqualTo("PRIVACY_PAGE");
        assertThat(withdrawalEvents()).containsExactly("ANSWERED|PAGE");
    }

    @Test
    @DisplayName("a Declined the team records withdraws the yes once, in its own answer")
    void aRecordedDeclineWithdrawsOnce() throws Exception {
        choose("""
                {"choice":"declined","note":{"kind":"email","body":"Please stop contacting me."}}""")
                .andExpect(status().isOk());

        assertThat(db.queryForObject("select do_not_contact_source from app_lm_person where id = ?::uuid",
                String.class, person)).isEqualTo("RECORDED_BY_TEAM");
        assertThat(withdrawalEvents()).hasSize(1);
        assertThat(db.queryForObject("select metadata ->> 'consentsWithdrawn' from app_lm_audit_event"
                + " where workspace_id = ?::uuid and event_type = 'PERSON_OBJECTION_RECORDED'", String.class,
                workspaceId)).isEqualTo("0");
    }

    private ResultActions choose(String json) throws Exception {
        return mvc.perform(put("/api/v1/candidates/" + person + "/consent")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private String keepOnFile(String column) {
        return db.queryForObject("select " + column + " from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE' order by created_at desc limit 1", String.class, person);
    }

    private List<String> withdrawalEvents() {
        return db.queryForList("select action || '|' || via from app_lm_person_consent_event"
                + " where person_id = ?::uuid and status = 'WITHDRAWN'", String.class, person);
    }
}
