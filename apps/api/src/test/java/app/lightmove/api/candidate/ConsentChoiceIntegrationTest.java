package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

/**
 * V280: a colleague records one of four answers — yes to every role, yes to the named roles, a no, or none to take back
 * a yes recorded by mistake — proved by a note or the person's consent evidence files, and a position reads where each
 * candidate stands, for staff only.
 */
@IntegrationTest
class ConsentChoiceIntegrationTest extends PipelineFlowSupport {

    private static final String TRACKING = """
            {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
             "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"legitimate_interest",
             "trackConsent":true,"keepOnFile":true,"keepOnFileMonths":24}""";

    private String cfo;
    private String treasurer;
    private String candidate;
    private String person;
    private String other;
    private String client;

    @BeforeEach
    void aPersonOnTwoPositions() throws Exception {
        firm("Consent Choice Firm");
        assertThat(write(admin, "PUT", "/api/v1/workspace/candidate-privacy", TRACKING).getResponse().getStatus())
                .isEqualTo(200);
        cfo = mandate("Chief Financial Officer");
        treasurer = mandate("Group Treasurer");
        JsonNode added = add(cfo, """
                {"fullName":"Noor Haddad","linkedinUrl":"https://www.linkedin.com/in/noor-haddad/",
                 "emails":[{"value":"noor.haddad@example.com"}]}""");
        candidate = added.get("id").asText();
        person = added.get("personId").asText();
        add(treasurer, """
                {"fullName":"Noor Haddad","linkedinUrl":"https://www.linkedin.com/in/noor-haddad/"}""");
        other = add(cfo, """
                {"fullName":"Omar Farouk","linkedinUrl":"https://www.linkedin.com/in/omar-farouk/"}""")
                .get("personId").asText();
        client = clientOn(cfo);
    }

    @Test
    @DisplayName("a yes to every role keeps them on file for the firm's months, proved by a note in the caller's name")
    void aYesToEveryRole() throws Exception {
        Instant at = Instant.now().minus(2, ChronoUnit.HOURS);

        JsonNode record = body(choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Happy to hear about any role.","occurredAt":"%s"}}"""
                .formatted(at)).andExpect(status().isOk()).andReturn());

        Instant answeredAt = at.truncatedTo(ChronoUnit.MINUTES);
        assertThat(db.queryForObject("select status from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'", String.class, person)).isEqualTo("GIVEN");
        assertThat(db.queryForObject("select answered_channel from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'", String.class, person)).isEqualTo("PHONE");
        assertThat(timestamp("select answered_at from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'")).isEqualTo(answeredAt);
        assertThat(timestamp("select valid_until from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'"))
                .isEqualTo(answeredAt.atZone(ZoneOffset.UTC).plusMonths(24).toInstant());

        String noteId = db.queryForObject("select evidence_note_id::text from app_lm_person_consent"
                + " where person_id = ?::uuid and purpose = 'KEEP_ON_FILE'", String.class, person);
        assertThat(noteId).isNotNull();
        assertThat(db.queryForObject("select n.kind || '|' || n.body || '|' || (n.author_user_id = u.id)"
                        + " from app_lm_person_note n, app_lm_user u where n.id = ?::uuid and u.email = ?",
                String.class, noteId, "alok@" + domain)).isEqualTo("CALL|Happy to hear about any role.|true");
        assertThat(timestamp("select occurred_at from app_lm_person_note where person_id = ?::uuid"))
                .isEqualTo(answeredAt);
        assertThat(db.queryForObject("select evidence_note_id::text from app_lm_person_consent_event"
                + " where person_id = ?::uuid and action = 'RECORDED'", String.class, person)).isEqualTo(noteId);

        assertThat(db.queryForList("select kind from app_lm_person_activity where person_id = ?::uuid"
                + " and kind in ('CONSENT_ANSWERED', 'NOTE_ADDED')", String.class, person))
                .as("one line for the answer, naming its note").containsExactly("CONSENT_ANSWERED");
        assertThat(db.queryForObject("select details ->> 'choice' || '|' || (details ->> 'noteId')"
                        + " from app_lm_person_activity where person_id = ?::uuid and kind = 'CONSENT_ANSWERED'",
                String.class, person)).isEqualTo("all_roles|" + noteId);
        assertThat(db.queryForList("select metadata ->> 'choice' from app_lm_audit_event where workspace_id = ?::uuid"
                + " and event_type = 'PERSON_CONSENT_RECORDED'", String.class, workspaceId))
                .containsExactly("all_roles");

        assertThat(record.at("/privacy/standing/choice").asText()).isEqualTo("all_roles");
        assertThat(record.at("/privacy/consents/0/evidenceNoteId").asText()).isEqualTo(noteId);

        JsonNode personWide = body(mvc.perform(get("/api/v1/candidates/" + person + "/timeline")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk()).andReturn());
        assertThat(personWide.get("entries")).as("the person's drawer reads the answer and its proof")
                .anySatisfy(entry -> {
                    assertThat(entry.get("kind").asText()).isEqualTo("CONSENT_ANSWERED");
                    assertThat(entry.at("/details/noteId").asText()).isEqualTo(noteId);
                });
    }

    @Test
    @DisplayName("a fresh yes to every role never shortens a keep-on-file consent already running")
    void aFreshYesNeverShortens() throws Exception {
        choose("""
                {"choice":"all_roles","note":{"kind":"meeting","body":"Yes, keep me on file."}}""")
                .andExpect(status().isOk());
        Instant later = Instant.now().plus(Duration.ofDays(30 * 30)).truncatedTo(ChronoUnit.MICROS);
        db.update("update app_lm_person_consent set valid_until = ? where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'", Timestamp.from(later), person);

        choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Still happy to be kept on file."}}""")
                .andExpect(status().isOk());

        assertThat(timestamp("select valid_until from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'")).isEqualTo(later);
    }

    @Test
    @DisplayName("a yes to this role names a position they are on, holds them while it is open, and files the note there")
    void aYesToThisRole() throws Exception {
        String board = mandate("Board Member");
        assertThat(fieldErrorsOf(choose("""
                {"choice":"this_role","note":{"kind":"call","body":"Yes to this one."}}""")
                .andExpect(status().isBadRequest()).andReturn()).has("projectIds")).isTrue();
        assertThat(fieldErrorsOf(choose("""
                {"choice":"this_role","projectIds":["%s"],"note":{"kind":"call","body":"Yes to this one."}}"""
                .formatted(board)).andExpect(status().isBadRequest()).andReturn()).has("projectIds")).isTrue();

        JsonNode record = body(choose("""
                {"choice":"this_role","projectIds":["%s"],"note":{"kind":"whatsapp","body":"Yes to the CFO role."}}"""
                .formatted(cfo)).andExpect(status().isOk()).andReturn());

        assertThat(db.queryForObject("select status || '|' || answered_channel || '|' || (valid_until is null)"
                + " from app_lm_person_consent where person_id = ?::uuid and purpose = 'MANDATE'"
                + " and project_id = ?::uuid", String.class, person, cfo)).isEqualTo("GIVEN|MESSAGE|true");
        assertThat(db.queryForObject("select count(*) from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'", Long.class, person)).isZero();
        assertThat(db.queryForObject("select project_id::text from app_lm_person_note where person_id = ?::uuid",
                String.class, person)).isEqualTo(cfo);
        assertThat(record.at("/privacy/standing/choice").asText()).isEqualTo("this_role");
        assertThat(record.at("/privacy/standing/thisRolePositionIds/0").asText()).isEqualTo(cfo);

        JsonNode row = positionRow(cfo, candidate);
        assertThat(row.get("standing").asText()).isEqualTo("this_role");
        assertThat(row.get("channel").asText()).isEqualTo("message");
        assertThat(row.get("noteId").asText()).isNotBlank();
        assertThat(positionRow(treasurer, null, person).get("standing").asText())
                .as("a yes to one role says nothing of another").isEqualTo("none");
    }

    @Test
    @DisplayName("a yes to only this role ends a yes to every role, as on their own page")
    void onlyThisRoleNarrowsAllRoles() throws Exception {
        choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Happy to hear about any role."}}""")
                .andExpect(status().isOk());

        JsonNode record = body(choose("""
                {"choice":"this_role","projectIds":["%s"],"note":{"kind":"call","body":"Only the CFO role now."}}"""
                .formatted(cfo)).andExpect(status().isOk()).andReturn());

        assertThat(db.queryForObject("select status from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'", String.class, person)).isEqualTo("WITHDRAWN");
        assertThat(db.queryForObject("select status from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'MANDATE' and project_id = ?::uuid", String.class, person, cfo)).isEqualTo("GIVEN");
        assertThat(record.at("/privacy/standing/choice").asText()).isEqualTo("this_role");
        assertThat(positionRow(treasurer, null, person).get("standing").asText())
                .as("the yes to every role no longer reaches another position").isEqualTo("none");
        assertThat(db.queryForObject("select count(*) from app_lm_person where id = ?::uuid and do_not_contact",
                Long.class, person)).as("narrowing is not an objection").isZero();
    }

    @Test
    @DisplayName("a no stops all contact, withdraws every yes, and hides them from every client")
    void aNoStopsEverything() throws Exception {
        choose("""
                {"choice":"this_role","projectIds":["%s"],"note":{"kind":"call","body":"Yes to the CFO role."}}"""
                .formatted(cfo)).andExpect(status().isOk());
        assertThat(read(client, candidatesUrl(cfo))).contains("Noor Haddad");

        choose("""
                {"choice":"declined","projectIds":["%s"],"note":{"kind":"email","body":"Please stop contacting me."}}"""
                .formatted(cfo)).andExpect(status().isOk());

        assertThat(db.queryForObject("select do_not_contact_source from app_lm_person where id = ?::uuid",
                String.class, person)).isEqualTo("RECORDED_BY_TEAM");
        assertThat(db.queryForObject("select status from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'", String.class, person)).isEqualTo("DECLINED");
        assertThat(db.queryForObject("select status from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'MANDATE' and project_id = ?::uuid", String.class, person, cfo))
                .isEqualTo("WITHDRAWN");
        assertThat(db.queryForList("select client_hidden_reason from app_lm_project_candidate where person_id = ?::uuid",
                String.class, person)).as("hidden on every position, not only the one named")
                .containsExactly("OBJECTED", "OBJECTED");
        assertThat(read(client, candidatesUrl(cfo))).contains("Omar Farouk").doesNotContain("Noor Haddad");
        assertThat(positionRow(cfo, candidate).get("standing").asText()).isEqualTo("declined");

        assertThat(codeOf(choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Changed their mind."}}""")
                .andExpect(status().isConflict()).andReturn())).isEqualTo("PERSON_OBJECTION_HELD");
        assertThat(codeOf(choose("""
                {"choice":"none","note":{"kind":"general","body":"Recorded by mistake."}}""")
                .andExpect(status().isConflict()).andReturn())).as("none never clears a no")
                .isEqualTo("PERSON_OBJECTION_HELD");
    }

    @Test
    @DisplayName("a note proving an answer stays as written until none clears it, which takes a note saying why")
    void noneUnlocksTheProof() throws Exception {
        choose("""
                {"choice":"this_role","projectIds":["%s"],"note":{"kind":"general","body":"Said yes in writing."}}"""
                .formatted(cfo)).andExpect(status().isOk());
        String proof = db.queryForObject("select evidence_note_id::text from app_lm_person_consent"
                + " where person_id = ?::uuid and purpose = 'MANDATE'", String.class, person);

        JsonNode listed = body(mvc.perform(get("/api/v1/candidates/" + person + "/notes")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk()).andReturn());
        assertThat(listed.get(0).get("lockedAsConsentProof").asBoolean()).isTrue();
        assertThat(listed.get(0).get("consentProof").asText()).isEqualTo("this_role");
        assertThat(listed.get(0).get("editable").asBoolean()).isFalse();
        assertThat(codeOf(write(admin, "PUT", noteUrl(proof), """
                {"body":"Said yes, I think."}"""))).isEqualTo("CONSENT_PROOF_LOCKED");
        assertThat(codeOf(mvc.perform(delete(noteUrl(proof)).header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONSENT_PROOF_LOCKED");

        assertThat(fieldErrorsOf(choose("""
                {"choice":"none","projectIds":["%s"],"note":{"kind":"general","body":"  "}}""".formatted(cfo))
                .andExpect(status().isBadRequest()).andReturn()).has("note.body")).isTrue();
        choose("""
                {"choice":"none","projectIds":["%s"],"note":{"kind":"general","body":"Recorded on the wrong person."}}"""
                .formatted(cfo)).andExpect(status().isOk());

        assertThat(db.queryForObject("select status from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'MANDATE'", String.class, person)).isEqualTo("CLEARED");
        assertThat(db.queryForObject("select do_not_contact from app_lm_person where id = ?::uuid", Boolean.class,
                person)).as("none is no objection").isFalse();
        assertThat(write(admin, "PUT", noteUrl(proof), """
                {"body":"Said yes, but to someone else."}""").getResponse().getStatus()).isEqualTo(200);
        assertThat(positionRow(cfo, candidate).get("standing").asText()).isEqualTo("none");
        assertThat(read(client, candidatesUrl(cfo))).as("a cleared answer hides nobody").contains("Noor Haddad");

        assertThat(fieldErrorsOf(choose("""
                {"choice":"none","note":{"kind":"general","body":"Nothing left to clear."}}""")
                .andExpect(status().isBadRequest()).andReturn()).has("choice")).isTrue();
    }

    @Test
    @DisplayName("clearing a yes to every role leaves each role's own yes, which only naming that position clears")
    void clearingEveryRoleLeavesEachRole() throws Exception {
        choose("""
                {"choice":"this_role","projectIds":["%s"],"note":{"kind":"call","body":"Yes to the CFO role."}}"""
                .formatted(cfo)).andExpect(status().isOk());
        choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Yes to any role."}}""").andExpect(status().isOk());

        choose("""
                {"choice":"none","note":{"kind":"general","body":"Recorded on the wrong person."}}""")
                .andExpect(status().isOk());

        assertThat(db.queryForObject("select status from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'", String.class, person)).isEqualTo("CLEARED");
        assertThat(db.queryForObject("select status from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'MANDATE' and project_id = ?::uuid", String.class, person, cfo))
                .isEqualTo("GIVEN");
        assertThat(positionRow(cfo, candidate).get("standing").asText()).isEqualTo("this_role");
    }

    @Test
    @DisplayName("a note proves only the answer standing on the consent now: a later answer frees it, and its tag goes")
    void aSupersededProofIsFreed() throws Exception {
        choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Yes to any role."}}""").andExpect(status().isOk());
        String first = db.queryForObject("select evidence_note_id::text from app_lm_person_consent"
                + " where person_id = ?::uuid and purpose = 'KEEP_ON_FILE'", String.class, person);

        choose("""
                {"choice":"declined","note":{"kind":"email","body":"Please stop contacting me."}}""")
                .andExpect(status().isOk());
        String declined = db.queryForObject("select evidence_note_id::text from app_lm_person_consent"
                + " where person_id = ?::uuid and purpose = 'KEEP_ON_FILE'", String.class, person);

        JsonNode listed = body(mvc.perform(get("/api/v1/candidates/" + person + "/notes")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk()).andReturn());
        assertThat(listed).anySatisfy(note -> {
            assertThat(note.get("id").asText()).isEqualTo(first);
            assertThat(note.get("lockedAsConsentProof").asBoolean()).isFalse();
            assertThat(note.hasNonNull("consentProof")).isFalse();
        });
        assertThat(listed).anySatisfy(note -> {
            assertThat(note.get("id").asText()).isEqualTo(declined);
            assertThat(note.get("consentProof").asText()).isEqualTo("declined");
        });
        assertThat(write(admin, "PUT", noteUrl(first), """
                {"body":"Yes to any role, until they changed their mind."}""").getResponse().getStatus())
                .isEqualTo(200);
    }

    @Test
    @DisplayName("an answer is proved by a note or their own consent evidence files, and a file stays while it proves one")
    void proofIsANoteOrTheirFiles() throws Exception {
        String theirs = upload(person, "Signed consent.pdf");
        String notTheirs = upload(other, "Someone else.pdf");

        assertThat(fieldErrorsOf(choose("""
                {"choice":"all_roles"}""").andExpect(status().isBadRequest()).andReturn()).has("note.body")).isTrue();
        assertThat(fieldErrorsOf(choose("""
                {"choice":"all_roles","documentIds":["%s"]}""".formatted(notTheirs))
                .andExpect(status().isBadRequest()).andReturn()).has("documentIds")).isTrue();
        assertThat(fieldErrorsOf(choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Yes.","occurredAt":"%s"}}"""
                .formatted(Instant.now().plus(2, ChronoUnit.HOURS))).andExpect(status().isBadRequest()).andReturn())
                .has("note.occurredAt")).isTrue();
        assertThat(codeOf(choose("""
                {"choice":"maybe","note":{"kind":"call","body":"Yes."}}""")
                .andExpect(status().isBadRequest()).andReturn())).isEqualTo("VALIDATION_FAILED");

        choose("""
                {"choice":"all_roles","documentIds":["%s"]}""".formatted(theirs)).andExpect(status().isOk());

        assertThat(db.queryForObject("select evidence_document_ids[1]::text || '|' || answered_channel"
                        + " from app_lm_person_consent where person_id = ?::uuid and purpose = 'KEEP_ON_FILE'",
                String.class, person)).isEqualTo(theirs + "|IN_WRITING");
        assertThat(db.queryForObject("select count(*) from app_lm_person_note where person_id = ?::uuid", Long.class,
                person)).as("no words, no note").isZero();
        assertThat(codeOf(mvc.perform(delete("/api/v1/candidates/" + person + "/documents/" + theirs)
                .header("Authorization", "Bearer " + admin)).andExpect(status().isConflict()).andReturn()))
                .isEqualTo("CONSENT_EVIDENCE_IN_USE");
    }

    @Test
    @DisplayName("a yes can send the person a copy of what was recorded, with a link to change their mind")
    void aCopyByEmail() throws Exception {
        choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Yes to any role."},"emailCopy":true}""")
                .andExpect(status().isOk());

        String text = Awaitility.await().atMost(Duration.ofSeconds(10))
                .until(() -> email.sent().stream()
                        .filter(message -> "noor.haddad@example.com".equalsIgnoreCase(message.to()))
                        .filter(message -> message.subject().startsWith("Your answer")).findFirst(),
                        Optional::isPresent)
                .orElseThrow().textBody();
        assertThat(text).contains("Keep your details on file for future roles").contains("/privacy/");
        assertThat(db.queryForObject("select metadata ->> 'copySent' from app_lm_audit_event"
                + " where workspace_id = ?::uuid and event_type = 'PERSON_CONSENT_RECORDED'", String.class,
                workspaceId)).isEqualTo("true");
    }

    @Test
    @DisplayName("no copy goes to an address on the suppression list, whatever the box said")
    void noCopyToASuppressedAddress() throws Exception {
        assertThat(write(admin, "POST", "/api/v1/workspace/suppressions", """
                {"email":"noor.haddad@example.com"}""").getResponse().getStatus()).isEqualTo(201);

        choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Yes to any role."},"emailCopy":true}""")
                .andExpect(status().isOk());

        assertThat(email.sent()).noneMatch(message -> "noor.haddad@example.com".equalsIgnoreCase(message.to())
                && message.subject().startsWith("Your answer"));
        assertThat(db.queryForObject("select metadata ->> 'copySent' from app_lm_audit_event"
                + " where workspace_id = ?::uuid and event_type = 'PERSON_CONSENT_RECORDED'", String.class,
                workspaceId)).isEqualTo("false");
    }

    @Test
    @DisplayName("where everyone stands on a position is the firm's to read: a client seat is refused it, and the answer")
    void thePositionReadIsStaffOnly() throws Exception {
        JsonNode position = body(mvc.perform(get("/api/v1/projects/" + cfo + "/consents")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk()).andReturn());
        assertThat(position.get("trackConsent").asBoolean()).isTrue();
        assertThat(position.get("rows")).hasSize(2)
                .allSatisfy(row -> assertThat(row.get("standing").asText()).isEqualTo("none"));

        mvc.perform(get("/api/v1/projects/" + cfo + "/consents").header("Authorization", "Bearer " + client))
                .andExpect(status().isForbidden());
        assertThat(write(client, "PUT", "/api/v1/candidates/" + person + "/consent", """
                {"choice":"all_roles","note":{"kind":"call","body":"Yes."}}""").getResponse().getStatus())
                .isEqualTo(403);
    }

    @Test
    @DisplayName("with consent tracking off, nothing is recorded")
    void trackingOff() throws Exception {
        assertThat(write(admin, "PUT", "/api/v1/workspace/candidate-privacy",
                TRACKING.replace("\"trackConsent\":true", "\"trackConsent\":false")).getResponse().getStatus())
                .isEqualTo(200);

        assertThat(codeOf(choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Yes."}}""")
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONSENT_REQUESTS_OFF");
        assertThat(body(mvc.perform(get("/api/v1/projects/" + cfo + "/consents")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk()).andReturn())
                .get("trackConsent").asBoolean()).isFalse();
    }

    private ResultActions choose(String json) throws Exception {
        return mvc.perform(put("/api/v1/candidates/" + person + "/consent")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private JsonNode positionRow(String projectId, String candidateId) throws Exception {
        return positionRow(projectId, candidateId, null);
    }

    private JsonNode positionRow(String projectId, String candidateId, String personId) throws Exception {
        JsonNode rows = body(mvc.perform(get("/api/v1/projects/" + projectId + "/consents")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk()).andReturn()).get("rows");
        for (JsonNode row : rows) {
            if (row.get("candidateId").asText().equals(candidateId) || row.get("personId").asText().equals(personId)) {
                return row;
            }
        }
        throw new AssertionError("no row for " + candidateId + " / " + personId + " in " + rows);
    }

    private String read(String token, String url) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String upload(String personId, String fileName) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", fileName, "application/pdf",
                ("%PDF-1.7\n" + fileName).getBytes(StandardCharsets.US_ASCII));
        return body(mvc.perform(multipart("/api/v1/candidates/" + personId + "/documents").file(file)
                        .param("category", "consent_evidence")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isCreated()).andReturn()).at("/document/id").asText();
    }

    private Instant timestamp(String query) {
        return db.queryForObject(query, Timestamp.class, person).toInstant();
    }

    private String noteUrl(String noteId) {
        return "/api/v1/candidates/" + person + "/notes/" + noteId;
    }

    private JsonNode fieldErrorsOf(MvcResult result) throws Exception {
        return body(result).get("fieldErrors");
    }
}
