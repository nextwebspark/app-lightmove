package app.lightmove.api.enrichment.contact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.RecordingContactFinder;
import app.lightmove.api.TestWorkspaceScopes;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.model.CandidateEmail;
import app.lightmove.api.candidate.model.FoundEmails;
import app.lightmove.api.candidate.model.FoundPhones;
import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.core.resilience.constant.VendorFailureKind;
import app.lightmove.api.core.resilience.model.VendorCall;
import app.lightmove.api.core.resilience.model.VendorException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/**
 * Pressing Find email or Find phone on an executive.
 *
 * <p>What must hold, in order of what it costs to get wrong: a value already held is never bought
 * again, a provider that has nothing is asked once and remembered, a spent quota leaves the row
 * untouched so a top-up makes the same press work, and someone who may only read the mandate may not
 * spend its credits.
 */
@IntegrationTest
@TestPropertySource(properties = "lightmove.data-protection.contact-lookup-blocked-jurisdictions=uae_difc")
class ContactLookupIntegrationTest extends FlowTestSupport {

    private static final FoundEmails EMAILS = new FoundEmails("contactout", List.of(
            new CandidateEmail("s.person@retailco.example", CandidateEmail.WORK, null),
            new CandidateEmail("sample.person@holdings.example", CandidateEmail.WORK, "Verified"),
            new CandidateEmail("sample.person@gmail.example", CandidateEmail.PERSONAL, null)));

    private static final FoundPhones PHONES =
            new FoundPhones("contactout", List.of("+12065550100", "651-555-0142"));

    @Autowired @FixtureJdbc JdbcTemplate fixture;
    @Autowired private RecordingContactFinder finder;
    @Autowired private CandidateService candidates;

    private String adminToken;
    private String workspaceId;

    @BeforeEach
    void resetTheProvider() {
        finder.clear();
    }

    @Test
    @DisplayName("finding an email fills the tiles and promotes the verified work address onto the row")
    void findingAnEmailPromotesTheVerifiedWorkAddress() throws Exception {
        String projectId = mandate("Contact Lookup Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");
        finder.answerEmailsWith(EMAILS);

        JsonNode answer = lookup(projectId, candidateId, "email", status().isOk());

        assertThat(answer.get("outcome").asText()).isEqualTo("found");
        JsonNode candidate = answer.get("candidate");
        JsonNode emails = candidate.get("contacts").get("emails");
        assertThat(emails).hasSize(3);
        // Personal before work, verified first within a kind — the order the drawer shows. Nobody chose a primary,
        // so none is flagged and the first stands in.
        assertThat(emails.get(0).get("kind").asText()).isEqualTo("personal");
        assertThat(emails.get(0).get("primary").asBoolean()).isFalse();
        assertThat(emails.get(1).get("address").asText()).isEqualTo("sample.person@holdings.example");
        assertThat(emails.get(1).get("verified").asBoolean()).isTrue();
        assertThat(emails.get(1).get("status").asText()).isEqualTo("Verified");
        assertThat(emails.get(1).get("kind").asText()).isEqualTo("work");
        assertThat(emails.get(1).get("source").asText()).isEqualTo("contactout");
        assertThat(emails.get(1).get("primary").asBoolean()).isFalse();
        assertThat(emails.get(2).get("address").asText()).isEqualTo("s.person@retailco.example");
        assertThat(candidate.get("contacts").get("source").asText()).isEqualTo("contactout");
        assertThat(candidate.get("contacts").get("emailsLookedUpAt").isNull()).isFalse();
        assertThat(candidate.get("contacts").get("phonesLookedUpAt").isNull()).isTrue();
    }

    @Test
    @DisplayName("a second press does not ask the provider again")
    void aSecondPressDoesNotAskAgain() throws Exception {
        String projectId = mandate("Twice Asked Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");
        finder.answerEmailsWith(EMAILS);

        lookup(projectId, candidateId, "email", status().isOk());
        JsonNode second = lookup(projectId, candidateId, "email", status().isOk());

        assertThat(second.get("outcome").asText()).isEqualTo("held");
        assertThat(second.get("candidate").get("contacts").get("emails")).hasSize(3);
        assertThat(finder.askedUrls()).hasSize(1);
    }

    @Test
    @DisplayName("a profile the provider has nothing on is remembered as a miss and never asked twice")
    void aMissIsAskedOnce() throws Exception {
        String projectId = mandate("Nothing On Record Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");

        JsonNode first = lookup(projectId, candidateId, "email", status().isOk());
        JsonNode second = lookup(projectId, candidateId, "email", status().isOk());

        assertThat(first.get("outcome").asText()).isEqualTo("none");
        assertThat(second.get("outcome").asText()).isEqualTo("none");
        assertThat(second.get("candidate").get("contacts").get("emailsLookedUpAt").isNull()).isFalse();
        assertThat(finder.askedUrls()).hasSize(1);
    }

    @Test
    @DisplayName("running out of credits is reported and leaves the row untouched, so a retry still works")
    void anExhaustedQuotaLeavesTheRowRetryable() throws Exception {
        String projectId = mandate("No Credits Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");
        finder.failWith(new VendorException(VendorCall.of("contactout", "people-linkedin-email"),
                VendorFailureKind.QUOTA_EXHAUSTED, null));

        assertThat(codeOf(mvc.perform(post(lookupUrl(projectId, candidateId, "email"))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andReturn()))
                .isEqualTo("CONTACT_LOOKUP_NO_CREDITS");

        finder.answerEmailsWith(EMAILS);
        JsonNode afterTopUp = lookup(projectId, candidateId, "email", status().isOk());

        assertThat(afterTopUp.get("outcome").asText()).isEqualTo("found");
        assertThat(afterTopUp.get("candidate").get("contacts").get("emails")).hasSize(3);
    }

    @Test
    @DisplayName("a person marked do not contact is refused before anything is spent, on every position")
    void doNotContactTurnsLookupsOff() throws Exception {
        String projectId = mandate("Do Not Contact Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");
        String personId = body(mvc.perform(get(candidatesUrl(projectId) + "/" + candidateId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("personId").asText();
        mvc.perform(put("/api/v1/candidates/" + personId + "/do-not-contact")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"doNotContact":true,"reason":"Asked us not to approach them."}"""))
                .andExpect(status().isOk());
        finder.answerEmailsWith(EMAILS);

        assertThat(codeOf(mvc.perform(post(lookupUrl(projectId, candidateId, "email"))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andReturn()))
                .isEqualTo("PERSON_DO_NOT_CONTACT");
        assertThat(finder.askedUrls()).isEmpty();
    }

    @Test
    @DisplayName("a person whose processing is restricted is refused before anything is spent")
    void restrictionTurnsLookupsOff() throws Exception {
        String projectId = mandate("Restricted Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");
        String personId = body(mvc.perform(get(candidatesUrl(projectId) + "/" + candidateId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("personId").asText();
        mvc.perform(put("/api/v1/candidates/" + personId + "/processing-restriction")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"restricted":true,"reason":"Contests what we hold about them."}"""))
                .andExpect(status().isOk());
        finder.answerEmailsWith(EMAILS);

        assertThat(codeOf(mvc.perform(post(lookupUrl(projectId, candidateId, "email"))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andReturn()))
                .isEqualTo("PERSON_PROCESSING_RESTRICTED");
        assertThat(finder.askedUrls()).isEmpty();
    }

    @Test
    @DisplayName("an executive with no LinkedIn profile is refused before anything is spent")
    void noProfileIsRefusedBeforeSpending() throws Exception {
        String projectId = mandate("No Profile Firm");
        String candidateId = body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Urlless Person"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();

        assertThat(codeOf(mvc.perform(post(lookupUrl(projectId, candidateId, "email"))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andReturn()))
                .isEqualTo("CONTACT_LOOKUP_NO_PROFILE");
        assertThat(finder.askedUrls()).isEmpty();
    }

    @Test
    @DisplayName("refusals do not eat the budget that guards what a lookup costs")
    void refusalsDoNotEatTheBudget() throws Exception {
        String projectId = mandate("Unspent Budget Firm");
        String urlless = body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Urlless Person"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        finder.answerEmailsWith(EMAILS);

        // Comfortably past lookups-per-user-per-minute, and not one of them can spend a credit.
        for (int refusal = 0; refusal < 25; refusal++) {
            mvc.perform(post(lookupUrl(projectId, urlless, "email"))
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isConflict());
        }

        String researchable = executive(projectId, "Sample Person", "sample-profile");
        assertThat(lookup(projectId, researchable, "email", status().isOk()).get("outcome").asText())
                .isEqualTo("found");
    }

    @Test
    @DisplayName("a write that loses the race is answered with what the winner stored")
    void theLoserOfARaceIsAnsweredWithTheWinnersRow() throws Exception {
        String projectId = mandate("Raced Write Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");

        // Both presses pass the guard before either writes, so both reach here with their own answer.
        UUID project = UUID.fromString(projectId);
        TestWorkspaceScopes.inProjectsWorkspace(fixture, project, () -> candidates.applyFoundEmails(null, project,
                UUID.fromString(candidateId), EMAILS));
        CandidateResponse loser = TestWorkspaceScopes.inProjectsWorkspace(fixture, project,
                () -> candidates.applyFoundEmails(null, project, UUID.fromString(candidateId),
                        new FoundEmails("contactout",
                                List.of(new CandidateEmail("later@retailco.example", CandidateEmail.WORK, null)))));

        // The second write is dropped, and the row it answers with is the first's — which is what the
        // endpoint now reads its outcome from, so the two halves of one response cannot disagree.
        assertThat(loser.contacts().emails()).hasSize(3);
        assertThat(loser.contacts().emails()).noneMatch(email -> email.address().equals("later@retailco.example"));
    }

    @Test
    @DisplayName("finding a phone does not spend the email lookup")
    void theTwoChannelsAreIndependent() throws Exception {
        String projectId = mandate("Two Channels Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");
        finder.answerPhonesWith(PHONES);

        JsonNode answer = lookup(projectId, candidateId, "phone", status().isOk());

        assertThat(answer.get("outcome").asText()).isEqualTo("found");
        JsonNode contacts = answer.get("candidate").get("contacts");
        assertThat(contacts.get("phones")).hasSize(2);
        assertThat(contacts.get("phones").get(0).get("number").asText()).isEqualTo("+12065550100");
        assertThat(contacts.get("phones").get(0).get("source").asText()).isEqualTo("contactout");
        assertThat(contacts.get("emailsLookedUpAt").isNull()).isTrue();
        assertThat(contacts.get("emails")).isEmpty();
    }

    @Test
    @DisplayName("a value typed by a person is not the provider's answer: the miss is still a miss")
    void aTypedAddressDoesNotHideAMiss() throws Exception {
        String projectId = mandate("Typed Then Asked Firm");
        String candidateId = body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Sample Person","email":"typed@them.example",
                                 "linkedinUrl":"https://www.linkedin.com/in/sample-profile"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();

        JsonNode answer = lookup(projectId, candidateId, "email", status().isOk());

        assertThat(answer.get("outcome").asText()).isEqualTo("none");
        JsonNode emails = answer.get("candidate").get("contacts").get("emails");
        assertThat(emails).hasSize(1);
        assertThat(emails.get(0).get("source").asText()).isEqualTo("manual");
    }

    @Test
    @DisplayName("every door leaves its value in the ledger under its own name")
    void everyDoorLeavesALedgerRow() throws Exception {
        String projectId = mandate("Every Door Firm");

        JsonNode typed = body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Typed Person","email":"typed@them.example","phone":"+971 50 000 0001"}"""))
                .andExpect(status().isCreated())
                .andReturn());
        JsonNode captured = body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Captured Person","email":"captured@them.example","source":"extension",
                                 "linkedinUrl":"https://www.linkedin.com/in/captured-person"}"""))
                .andExpect(status().isCreated())
                .andReturn());

        assertThat(typed.get("contacts").get("emails").get(0).get("source").asText()).isEqualTo("manual");
        assertThat(typed.get("contacts").get("phones").get(0).get("source").asText()).isEqualTo("manual");
        assertThat(typed.get("contacts").get("emails").get(0).get("kind").isNull()).isTrue();
        assertThat(captured.get("contacts").get("emails").get(0).get("source").asText()).isEqualTo("extension");

        // A value a later write supplies joins the ledger as a person's, beside what was captured;
        // only the Contact section's own save takes one away.
        JsonNode corrected = body(mvc.perform(put(candidatesUrl(projectId) + "/" + captured.get("id").asText())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Captured Person","email":"corrected@them.example","source":"extension",
                                 "linkedinUrl":"https://www.linkedin.com/in/captured-person"}"""))
                .andExpect(status().isOk())
                .andReturn());
        JsonNode emails = corrected.get("contacts").get("emails");
        assertThat(emails).hasSize(2);
        assertThat(emails.get(0).get("address").asText()).isEqualTo("captured@them.example");
        assertThat(emails.get(0).get("source").asText()).isEqualTo("extension");
        assertThat(emails.get(1).get("address").asText()).isEqualTo("corrected@them.example");
        assertThat(emails.get(1).get("source").asText()).isEqualTo("manual");
    }

    @Test
    @DisplayName("a deployment with no contact account reports the capability off and refuses the endpoint")
    void anUnconfiguredDeploymentOffersNothing() throws Exception {
        String projectId = mandate("No Provider Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");
        finder.offer(false);

        assertThat(body(mvc.perform(get("/api/v1/contact-lookup/config")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("enabled").asBoolean()).isFalse();

        assertThat(codeOf(mvc.perform(post(lookupUrl(projectId, candidateId, "email"))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isServiceUnavailable())
                .andReturn()))
                .isEqualTo("CONTACT_LOOKUP_UNAVAILABLE");
        assertThat(finder.askedUrls()).isEmpty();
    }

    @Test
    @DisplayName("the capability read says the buttons are offered when a provider is configured")
    void aConfiguredDeploymentOffersTheButtons() throws Exception {
        mandate("Configured Provider Firm");

        assertThat(body(mvc.perform(get("/api/v1/contact-lookup/config")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("enabled").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("a workspace in a jurisdiction held off is refused before anything is asked, and cannot switch it on")
    void aHeldJurisdictionIsRefusedBeforeTheProvider() throws Exception {
        String projectId = mandate("Held Jurisdiction Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");
        fixture.update("""
                INSERT INTO app_lm_workspace_candidate_privacy (workspace_id, jurisdiction) VALUES (?::uuid, 'UAE_DIFC')
                ON CONFLICT (workspace_id) DO UPDATE SET jurisdiction = 'UAE_DIFC'""", workspaceId);
        finder.answerEmailsWith(EMAILS);

        JsonNode config = body(mvc.perform(get("/api/v1/contact-lookup/config")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(config.get("offered").asBoolean()).isTrue();
        assertThat(config.get("enabled").asBoolean()).isFalse();
        assertThat(config.get("locked").asBoolean()).isTrue();

        String creditEntries = "select count(*) from app_lm_credit_entry where workspace_id = ?::uuid";
        Integer entriesBefore = fixture.queryForObject(creditEntries, Integer.class, workspaceId);
        assertThat(codeOf(mvc.perform(post(lookupUrl(projectId, candidateId, "email"))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andReturn()))
                .isEqualTo("CONTACT_LOOKUP_LOCKED");
        assertThat(finder.askedUrls()).isEmpty();
        assertThat(fixture.queryForObject(creditEntries, Integer.class, workspaceId)).isEqualTo(entriesBefore);

        assertThat(codeOf(mvc.perform(put("/api/v1/workspace/contact-lookup")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":true}"""))
                .andExpect(status().isConflict())
                .andReturn()))
                .isEqualTo("CONTACT_LOOKUP_LOCKED");

        fixture.update("UPDATE app_lm_workspace_candidate_privacy SET jurisdiction = 'EU' WHERE workspace_id = ?::uuid",
                workspaceId);
        assertThat(lookup(projectId, candidateId, "email", status().isOk()).get("outcome").asText())
                .isEqualTo("found");
    }

    @Test
    @DisplayName("an admin's switch turns lookup off, an answer already bought included, and audits the change")
    void theAdminsSwitchTurnsLookupOff() throws Exception {
        String projectId = mandate("Switched Off Firm");
        String candidateId = executive(projectId, "Sample Person", "sample-profile");
        finder.answerEmailsWith(EMAILS);
        lookup(projectId, candidateId, "email", status().isOk());

        JsonNode off = switchLookup(false);
        assertThat(off.get("enabled").asBoolean()).isFalse();
        assertThat(off.get("locked").asBoolean()).isFalse();
        assertThat(codeOf(mvc.perform(post(lookupUrl(projectId, candidateId, "email"))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andReturn()))
                .isEqualTo("CONTACT_LOOKUP_TURNED_OFF");
        assertThat(fixture.queryForObject("""
                select count(*) from app_lm_audit_event
                where workspace_id = ?::uuid and event_type = 'WORKSPACE_UPDATED'
                  and metadata->>'section' = 'contactLookup' and metadata->>'to' = 'off'""",
                Integer.class, workspaceId)).isOne();

        switchLookup(false);
        assertThat(fixture.queryForObject("""
                select count(*) from app_lm_audit_event
                where workspace_id = ?::uuid and metadata->>'section' = 'contactLookup'""",
                Integer.class, workspaceId)).isOne();

        assertThat(switchLookup(true).get("enabled").asBoolean()).isTrue();
        assertThat(lookup(projectId, candidateId, "email", status().isOk()).get("outcome").asText())
                .isEqualTo("held");
        assertThat(finder.askedUrls()).hasSize(1);
    }

    @Test
    @DisplayName("only an admin may change the switch")
    void onlyAnAdminMayChangeTheSwitch() throws Exception {
        mandate("Member Switch Firm");
        String member = "member@" + domain;
        inviteAndAccept(adminToken, "Mia Member", member, "MEMBER");

        mvc.perform(put("/api/v1/workspace/contact-lookup")
                        .header("Authorization", "Bearer " + login(member))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":false}"""))
                .andExpect(status().isForbidden());
    }

    private JsonNode switchLookup(boolean enabled) throws Exception {
        return body(mvc.perform(put("/api/v1/workspace/contact-lookup")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":%s}""".formatted(enabled)))
                .andExpect(status().isOk())
                .andReturn());
    }

    @Test
    @DisplayName("a client representative may read the mandate and may not spend its credits")
    void aClientRepresentativeMayNotSpend() throws Exception {
        String alok = "alok@" + domain;
        createWorkspace(verifiedUser("Alok Kumar", alok), "Client Rep Firm");
        adminToken = login(alok);

        String clientId = body(mvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customName":"Rep Client"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        String projectId = body(mvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":"%s","positionTitle":"Group CFO"}
                                """.formatted(clientId)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        String candidateId = executive(projectId, "Sample Person", "sample-profile");

        String repEmail = "chair@rep-client.example";
        String representativeId = body(mvc.perform(post("/api/v1/clients/" + clientId + "/representatives")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Ext Rep","position":"Chair","email":"%s"}
                                """.formatted(repEmail)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        String rep = body(mvc.perform(post("/api/v1/onboarding/accept-invitation-signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"Ext Rep","password":"%s","termsAccepted":true}
                                """.formatted(email.latestTokenFor(repEmail), PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn()).get("accessToken").asText();
        mvc.perform(post("/api/v1/projects/" + projectId + "/representatives")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"representativeId":"%s"}""".formatted(representativeId)))
                .andExpect(status().isOk());

        // They hold WORK_VIEW, so the mandate's people are theirs to read...
        mvc.perform(get(candidatesUrl(projectId)).header("Authorization", "Bearer " + rep))
                .andExpect(status().isOk());

        // ...and the buttons are WORK_EXECUTE, because pressing one writes to the row and bills us.
        mvc.perform(post(lookupUrl(projectId, candidateId, "email"))
                        .header("Authorization", "Bearer " + rep))
                .andExpect(status().isForbidden());
        assertThat(finder.askedUrls()).isEmpty();
    }

    private JsonNode lookup(String projectId, String candidateId, String channel,
                            org.springframework.test.web.servlet.ResultMatcher expected) throws Exception {
        return body(mvc.perform(post(lookupUrl(projectId, candidateId, channel))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(expected)
                .andReturn());
    }

    private static String lookupUrl(String projectId, String candidateId, String channel) {
        return candidatesUrl(projectId) + "/" + candidateId + "/contact/" + channel;
    }

    private static String candidatesUrl(String projectId) {
        return "/api/v1/projects/" + projectId + "/candidates";
    }

    private String executive(String projectId, String fullName, String slug) throws Exception {
        return body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"%s",
                                 "linkedinUrl":"https://www.linkedin.com/in/%s"}
                                """.formatted(fullName, slug)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private String mandate(String firmName) throws Exception {
        String alok = "alok@" + domain;
        workspaceId = createWorkspace(verifiedUser("Alok Kumar", alok), firmName);
        adminToken = login(alok);

        String clientId = body(mvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customName":"Lookup Client"}"""))
                .andReturn()).get("id").asText();
        return body(mvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":"%s","positionTitle":"Group CFO"}
                                """.formatted(clientId)))
                .andReturn()).get("id").asText();
    }
}
