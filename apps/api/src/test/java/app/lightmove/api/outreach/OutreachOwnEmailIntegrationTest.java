package app.lightmove.api.outreach;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.RecordingMailboxGateway;
import app.lightmove.api.TestWorkspaceScopes;
import app.lightmove.api.core.resilience.constant.VendorFailureKind;
import app.lightmove.api.core.resilience.model.VendorCall;
import app.lightmove.api.core.resilience.model.VendorException;
import app.lightmove.api.outreach.constant.MailboxGatewayKind;
import app.lightmove.api.outreach.model.GrantedMailbox;
import app.lightmove.api.outreach.model.InboundMessage;
import app.lightmove.api.outreach.model.OutgoingEmail;
import app.lightmove.api.outreach.model.SentEmail;
import app.lightmove.api.outreach.repository.OutreachMessageClaims;
import app.lightmove.api.outreach.service.OutreachDispatcher;
import app.lightmove.api.outreach.service.OutreachInboxService;
import app.lightmove.api.outreach.service.OutreachMessageSendService;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

/**
 * Phase 3 of docs/outreach-conversations.md: a consultant's own email to one executive — a first email or a reply
 * in their thread — checked when written, held as a scheduled line, sent by the dispatcher once and never again,
 * and what that send means for the person, their reply task and a sequence still running in the thread.
 */
@IntegrationTest
class OutreachOwnEmailIntegrationTest extends FlowTestSupport {

    private static final String MAILBOX = "consultant@firm.example";

    @Autowired private RecordingMailboxGateway gateway;
    @Autowired private OutreachDispatcher dispatcher;
    @Autowired private OutreachInboxService inbox;
    @Autowired @FixtureJdbc private JdbcTemplate jdbc;

    @Autowired private OutreachMessageSendService ownSends;
    @Autowired private OutreachMessageClaims claims;

    private String consultant;
    private String clientId;
    private String projectId;
    private String priya;
    private String priyaAddress;

    @BeforeEach
    void setUp() throws Exception {
        gateway.clear();
        // The suite shares one database: anything other classes left due would otherwise go out in these passes.
        jdbc.update("update app_lm_outreach_enrollment set status = 'STOPPED', stop_reason = 'MANUAL', "
                + "next_send_at = null, sending_since = null where status in ('SCHEDULED', 'ACTIVE')");
        jdbc.update("update app_lm_outreach_message set status = 'CANCELLED', sending_since = null "
                + "where status = 'SCHEDULED'");
        String consultantEmail = "yara@" + domain;
        // Its own name: the suite shares one database, and a name runs out of free slugs after 99 workspaces.
        createWorkspace(verifiedUser("Yara Haddad", consultantEmail), "Own Email Partners");
        consultant = login(consultantEmail);
        clientId = body(as(consultant, post("/api/v1/clients").contentType(MediaType.APPLICATION_JSON)
                .content("{\"customName\":\"Acme Holdings\"}")).andExpect(status().isCreated()).andReturn())
                .get("id").asText();
        projectId = body(as(consultant, post("/api/v1/projects").contentType(MediaType.APPLICATION_JSON)
                .content("{\"clientId\":\"%s\",\"positionTitle\":\"Group CFO\"}".formatted(clientId)))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        gateway.grant(new GrantedMailbox("grant-" + domain, MAILBOX, "google"));
        connectMailbox(consultant);
        priyaAddress = "priya@" + domain;
        priya = executive("Priya Raman", priyaAddress);
    }

    @Test
    @DisplayName("a first email goes once, as Markdown rendered safe, and moves the person to Contacted")
    void aFirstEmailGoesOnce() throws Exception {
        JsonNode scheduled = send("""
                {"toAddress":"%s","subject":"A conversation","replyInThread":false,
                 "body":"Hi {{firstName}},\\n\\n**Group CFO** <script>x</script> [brief](javascript:alert(1))"}"""
                .formatted(priyaAddress));
        assertThat(scheduled.get("status").asText()).isEqualTo("SCHEDULED");
        assertThat(gateway.sent()).isEmpty();

        Instant now = Instant.now().plusSeconds(5);
        dispatcher.dispatchAt(now);
        dispatcher.dispatchAt(now.plusSeconds(60));

        List<RecordingMailboxGateway.SentRecord> sent = gateway.sent();
        assertThat(sent).hasSize(1);
        OutgoingEmail email = sent.getFirst().email();
        assertThat(email.to()).isEqualTo(priyaAddress);
        assertThat(email.subject()).isEqualTo("A conversation");
        assertThat(email.replyToMessageId()).isNull();
        assertThat(email.htmlBody()).contains("Hi Priya,", "<strong>Group CFO</strong>", "&lt;script&gt;")
                .doesNotContain("<script>", "javascript:");
        Map<String, Object> line = line(scheduled.get("id").asText());
        assertThat(line).containsEntry("status", "SENT").containsEntry("kind", "MANUAL")
                .containsEntry("body_format", "MARKDOWN");
        assertThat(line.get("sent_at")).isNotNull();
        assertThat(line.get("thread_id")).isNotNull();
        assertThat(candidateStatus()).isEqualTo("contacted");
        assertThat(activityKinds()).contains("EMAIL_SENT");
    }

    @Test
    @DisplayName("a chosen signature goes under the words as it was drawn when written, and never into the text")
    void theSignatureGoesAsWritten() throws Exception {
        String signatureId = signature(consultant, """
                {"name":"Short reply","layout":"MINIMAL","fields":{"title":"Partner"}}""");
        JsonNode scheduled = send("""
                {"toAddress":"%s","subject":"A conversation","replyInThread":false,"body":"Hello","signatureId":"%s"}"""
                .formatted(priyaAddress, signatureId));
        as(consultant, put("/api/v1/me/signatures/" + signatureId).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Short reply","layout":"MINIMAL","fields":{"title":"Changed since"}}"""))
                .andExpect(status().isOk());

        dispatcher.dispatchAt(Instant.now().plusSeconds(5));

        String html = gateway.sent().getLast().email().htmlBody();
        assertThat(html).contains("<p>Hello</p>", "<strong>Yara Haddad</strong> · Partner").doesNotContain("Changed since");
        assertThat(html.indexOf("Hello")).isLessThan(html.indexOf("Yara Haddad"));
        assertThat(line(scheduled.get("id").asText())).containsEntry("body_text", "Hello");
    }

    @Test
    @DisplayName("a scheduled email keeps the signature drawn when it was written, however it is edited before it goes")
    void aScheduledEmailKeepsItsSignature() throws Exception {
        String signatureId = signature(consultant, """
                {"name":"Formal","layout":"CLASSIC","fields":{"title":"Partner"}}""");
        Instant later = Instant.now().plus(Duration.ofHours(2));
        send("""
                {"toAddress":"%s","subject":"Later","replyInThread":false,"body":"Hello","sendAt":"%s","signatureId":"%s"}"""
                .formatted(priyaAddress, later, signatureId));
        as(consultant, put("/api/v1/me/signatures/" + signatureId).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Formal","layout":"CLASSIC","fields":{"title":"Changed since"}}"""))
                .andExpect(status().isOk());

        dispatcher.dispatchAt(Instant.now().plusSeconds(5));
        assertThat(gateway.sent()).isEmpty();
        dispatcher.dispatchAt(later.plusSeconds(60));

        assertThat(gateway.sent().getLast().email().htmlBody()).contains("Partner").doesNotContain("Changed since");
    }

    @Test
    @DisplayName("a reply carries the signature under its own words and still answers the executive's message")
    void aReplyCarriesTheSignature() throws Exception {
        start(createSequence(), priyaAddress);
        Instant monday = nextMondayTen();
        dispatcher.dispatchAt(monday);
        String thread = (String) enrollment().get("thread_id");
        String theirs = gateway.writeInto(thread, priyaAddress, "Happy to talk.");
        inbox.pollListeningThreads(monday.plus(Duration.ofMinutes(15)));
        String signatureId = signature(consultant, """
                {"name":"Short reply","layout":"MINIMAL","fields":{"title":"Partner"}}""");

        send("""
                {"toAddress":"%s","replyInThread":true,"body":"Thursday at 10?","signatureId":"%s"}"""
                .formatted(priyaAddress, signatureId));
        dispatcher.dispatchAt(Instant.now().plusSeconds(5));

        OutgoingEmail email = gateway.sent().getLast().email();
        assertThat(email.replyToMessageId()).isEqualTo(theirs);
        assertThat(email.htmlBody()).contains("Thursday at 10?", "<strong>Yara Haddad</strong> · Partner");
        assertThat(email.htmlBody().indexOf("Thursday")).isLessThan(email.htmlBody().indexOf("Yara Haddad"));
    }

    @Test
    @DisplayName("a signature showing Book a call has its page made before the email is written, never a dead link")
    void aBookingSignatureMakesThePageFirst() throws Exception {
        String signatureId = signature(consultant, """
                {"name":"With booking","layout":"CLASSIC","showBookingLink":true}""");
        assertThat(gateway.bookingPages()).isEmpty();

        send("""
                {"toAddress":"%s","subject":"A conversation","replyInThread":false,"body":"Hello","signatureId":"%s"}"""
                .formatted(priyaAddress, signatureId));

        assertThat(gateway.bookingPages()).hasSize(1);
        String slug = jdbc.queryForObject("select booking_slug from app_lm_mailbox_connection where grant_id = ?",
                String.class, "grant-" + domain);
        dispatcher.dispatchAt(Instant.now().plusSeconds(5));
        assertThat(gateway.sent().getLast().email().htmlBody()).contains("/book/" + slug, "Book a call with me")
                .doesNotContain("/book/your-link");
    }

    @Test
    @DisplayName("no signature sends none, and another person's is refused before anything is written")
    void onlyTheSendersOwnSignature() throws Exception {
        inviteAndAccept(consultant, "Omar Saleh", "omar@" + domain, "MEMBER");
        String omars = signature(login("omar@" + domain), """
                {"name":"Omar's","layout":"CLASSIC"}""");

        MvcResult refused = sendExpecting(status().isNotFound(), """
                {"toAddress":"%s","subject":"A conversation","replyInThread":false,"body":"Hello","signatureId":"%s"}"""
                .formatted(priyaAddress, omars)).andReturn();
        assertThat(codeOf(refused)).isEqualTo("EMAIL_SIGNATURE_NOT_FOUND");
        assertThat(jdbc.queryForObject("select count(*) from app_lm_outreach_message where candidate_id = ?::uuid",
                Integer.class, priya)).isZero();

        send("""
                {"toAddress":"%s","subject":"A conversation","replyInThread":false,"body":"Hello"}"""
                .formatted(priyaAddress));
        dispatcher.dispatchAt(Instant.now().plusSeconds(5));
        assertThat(gateway.sent().getLast().email().htmlBody()).startsWith("<p>Hello</p><p style=");
    }

    @Test
    @DisplayName("the mailbox's test email carries the default signature, so it is seen as an executive will see it")
    void theTestEmailCarriesTheDefault() throws Exception {
        signature(consultant, """
                {"name":"Formal","layout":"CLASSIC","fields":{"title":"Partner"},"isDefault":true}""");

        as(consultant, post("/api/v1/outreach/mailbox/test")).andExpect(status().is2xxSuccessful());

        assertThat(gateway.sent().getLast().email().htmlBody()).contains("This is a test from Uncava", "Partner");
    }

    @Test
    @DisplayName("a booking page the mail service cannot make leaves Book a call off the test email, never fails it")
    void theTestEmailOutlivesTheBookingPage() throws Exception {
        signature(consultant, """
                {"name":"Formal","layout":"CLASSIC","fields":{"title":"Partner"},"showBookingLink":true,"isDefault":true}""");
        gateway.failBookingPagesWith(new VendorException(VendorCall.of("nylas", "create-booking-page"),
                VendorFailureKind.UNAVAILABLE, null));

        as(consultant, post("/api/v1/outreach/mailbox/test")).andExpect(status().is2xxSuccessful());

        assertThat(gateway.sent().getLast().email().htmlBody())
                .contains("This is a test from Uncava", "Partner").doesNotContain("/book/");
    }

    @Test
    @DisplayName("Send test to me sends the signature being edited, unsaved, from the mailbox to itself")
    void theSignatureTestSendsTheDraft() throws Exception {
        signature(consultant, """
                {"name":"Formal","layout":"CLASSIC","fields":{"title":"Partner"},"isDefault":true}""");

        JsonNode sent = body(as(consultant, post("/api/v1/me/signatures/test").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Draft","layout":"CUSTOM","customBody":"Direct +971 4 000 0000\\n\\nMobile +971 50 000 0000"}"""))
                .andExpect(status().isOk()).andReturn());

        assertThat(sent.get("sentTo").asText()).isEqualTo(MAILBOX);
        OutgoingEmail email = gateway.sent().getLast().email();
        assertThat(email.to()).isEqualTo(MAILBOX);
        assertThat(email.htmlBody()).contains("how your signature looks", "Direct +971 4 000 0000", "Mobile +971 50 000 0000")
                .doesNotContain("Partner");
    }

    private String signature(String token, String json) throws Exception {
        return body(as(token, post("/api/v1/me/signatures").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
    }

    @Test
    @DisplayName("writing an email tells the position's open screens, from the line's own write")
    void writingAnEmailAnnouncesIt() throws Exception {
        MvcResult stream = openStream("/api/v1/projects/" + projectId + "/stream", consultant);
        awaitContent(stream, "event:connected");

        send("""
                {"toAddress":"%s","subject":"A conversation","replyInThread":false,"body":"Hello"}"""
                .formatted(priyaAddress));

        awaitContent(stream, "\"outreach\"");
    }

    @Test
    @DisplayName("the conversation tells the composer what an email would do, and the mailbox what it has sent")
    void theComposerIsToldBeforeSending() throws Exception {
        JsonNode before = conversation();
        assertThat(before.at("/composer/replySubject").isNull()).as("no thread to reply in yet").isTrue();
        assertThat(before.at("/composer/emailSentMovesTo/statusKey").asText()).isEqualTo("contacted");
        assertThat(before.at("/contact/emails/0/address").asText()).isEqualTo(priyaAddress);
        assertThat(before.at("/contact/doNotContact").asBoolean()).isFalse();
        assertThat(mailbox().get("sentToday").asLong()).isZero();

        send("""
                {"toAddress":"%s","subject":"A conversation","replyInThread":false,"body":"Hello"}"""
                .formatted(priyaAddress));
        dispatcher.dispatchAt(Instant.now().plusSeconds(5));
        send("""
                {"toAddress":"%s","subject":"Later","replyInThread":false,"body":"Hello","sendAt":"%s"}"""
                .formatted(priyaAddress, Instant.now().plus(Duration.ofHours(2))));
        markDoNotContact();

        JsonNode after = conversation();
        assertThat(after.at("/composer/replySubject").asText()).isEqualTo("Re: A conversation");
        assertThat(after.at("/composer/replyStopsRun").asBoolean()).as("no run in that thread").isFalse();
        assertThat(after.at("/composer/emailSentMovesTo").isNull()).as("already Contacted: they stay").isTrue();
        assertThat(after.at("/contact/doNotContact").asBoolean()).isTrue();
        JsonNode connection = mailbox();
        assertThat(connection.get("sentToday").asLong()).isEqualTo(1);
        assertThat(connection.get("scheduledEmails").asLong())
                .as("the objection fails the waiting email at once, as the stop link does (#1489)").isZero();
    }

    @Test
    @DisplayName("a reply in the thread answers the executive's own message, closes the reply task, keeps the subject")
    void aReplyAnswersTheThread() throws Exception {
        start(createSequence(), priyaAddress);
        Instant monday = nextMondayTen();
        dispatcher.dispatchAt(monday);
        String thread = (String) enrollment().get("thread_id");
        String theirs = gateway.writeInto(thread, priyaAddress, "Happy to talk.");
        inbox.pollListeningThreads(monday.plus(Duration.ofMinutes(15)));
        assertThat(openReplyTasks()).isEqualTo(1);

        JsonNode scheduled = send("""
                {"toAddress":"%s","replyInThread":true,"body":"Thursday at 10?"}""".formatted(priyaAddress));
        dispatcher.dispatchAt(Instant.now().plusSeconds(5));

        OutgoingEmail email = gateway.sent().getLast().email();
        assertThat(email.replyToMessageId()).isEqualTo(theirs);
        assertThat(email.subject()).isEqualTo("Re: Confidential: Group CFO");
        assertThat(line(scheduled.get("id").asText())).containsEntry("thread_id", thread);
        assertThat(openReplyTasks()).isZero();
    }

    @Test
    @DisplayName("an email into a thread a sequence is still running stops the sequence")
    void anOwnEmailTakesTheThreadOver() throws Exception {
        start(createSequence(), priyaAddress);
        dispatcher.dispatchAt(nextMondayTen());
        assertThat(enrollment().get("status")).isEqualTo("ACTIVE");
        assertThat(conversation().at("/composer/replyStopsRun").asBoolean()).isTrue();

        send("""
                {"toAddress":"%s","replyInThread":true,"body":"A word before my colleague writes again."}"""
                .formatted(priyaAddress));
        dispatcher.dispatchAt(Instant.now().plusSeconds(5));

        assertThat(enrollment()).containsEntry("status", "STOPPED").containsEntry("stop_reason", "MANUAL");
    }

    @Test
    @DisplayName("a scheduled email waits for its time, can be cancelled until it is taken, and never goes after")
    void aScheduledEmailCanBeCancelled() throws Exception {
        Instant later = Instant.now().plus(Duration.ofHours(2));
        String id = send("""
                {"toAddress":"%s","subject":"Later","replyInThread":false,"body":"Hello","sendAt":"%s"}"""
                .formatted(priyaAddress, later)).get("id").asText();

        dispatcher.dispatchAt(Instant.now().plusSeconds(5));
        assertThat(gateway.sent()).isEmpty();
        as(consultant, delete(outreach("/messages/" + id))).andExpect(status().isNoContent());
        dispatcher.dispatchAt(later.plusSeconds(60));

        assertThat(gateway.sent()).isEmpty();
        assertThat(line(id)).containsEntry("status", "CANCELLED");
        as(consultant, delete(outreach("/messages/" + id))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OUTREACH_MESSAGE_NOT_SCHEDULED"));
    }

    @Test
    @DisplayName("at the day's cap Send now is refused, and a scheduled email waits for the next morning")
    void theDailyCapHolds() throws Exception {
        // The cap counts the mailbox's own day: run within minutes of its midnight (19:55 UTC in Dubai), the "soon"
        // email fell on tomorrow and went. Pin a zone at least six hours from midnight; Auckland is UTC+12/13.
        int utcHour = LocalTime.now(ZoneOffset.UTC).getHour();
        jdbc.update("update app_lm_mailbox_connection set time_zone = ? where grant_id = ?",
                utcHour >= 6 && utcHour < 18 ? "UTC" : "Pacific/Auckland", "grant-" + domain);
        jdbc.update("insert into app_lm_workspace_availability (workspace_id, daily_email_cap) "
                + "select workspace_id, 1 from app_lm_mailbox_connection where grant_id = ?", "grant-" + domain);
        send("""
                {"toAddress":"%s","subject":"First","replyInThread":false,"body":"Hello"}""".formatted(priyaAddress));
        dispatcher.dispatchAt(Instant.now().plusSeconds(5));
        assertThat(gateway.sent()).hasSize(1);

        sendExpecting(status().isConflict(), """
                {"toAddress":"%s","subject":"Now","replyInThread":false,"body":"Hello"}""".formatted(priyaAddress))
                .andExpect(jsonPath("$.code").value("OUTREACH_DAILY_CAP_REACHED"));
        Instant soon = Instant.now().plus(Duration.ofMinutes(5));
        String id = send("""
                {"toAddress":"%s","subject":"Soon","replyInThread":false,"body":"Hello","sendAt":"%s"}"""
                .formatted(priyaAddress, soon)).get("id").asText();
        dispatcher.dispatchAt(soon.plusSeconds(1));

        assertThat(gateway.sent()).hasSize(1);
        Map<String, Object> line = line(id);
        assertThat(line).containsEntry("status", "SCHEDULED");
        assertThat(((Timestamp) line.get("send_at")).toInstant()).isAfter(soon.plus(Duration.ofHours(1)));
    }

    @Test
    @DisplayName("what the composer refuses: do not contact, an address off the record, a reply with no thread, "
            + "a first email with no subject")
    void theComposerRefuses() throws Exception {
        sendExpecting(status().isBadRequest(), """
                {"toAddress":"someone@else.example","subject":"Hi","replyInThread":false,"body":"Hello"}""")
                .andExpect(jsonPath("$.code").value("OUTREACH_ADDRESS_NOT_ON_FILE"));
        sendExpecting(status().isConflict(), """
                {"toAddress":"%s","replyInThread":true,"body":"Hello"}""".formatted(priyaAddress))
                .andExpect(jsonPath("$.code").value("OUTREACH_THREAD_UNAVAILABLE"));
        sendExpecting(status().isBadRequest(), """
                {"toAddress":"%s","subject":" ","replyInThread":false,"body":"Hello"}""".formatted(priyaAddress));
        markDoNotContact();
        sendExpecting(status().isConflict(), """
                {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello"}""".formatted(priyaAddress))
                .andExpect(jsonPath("$.code").value("OUTREACH_DO_NOT_CONTACT"));
    }

    @Test
    @DisplayName("marked do not contact while it waited, the email fails unsent and asks no attention it could never clear")
    void doNotContactAtSendFailsIt() throws Exception {
        String id = send("""
                {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello"}""".formatted(priyaAddress))
                .get("id").asText();
        markDoNotContact();

        dispatcher.dispatchAt(Instant.now().plusSeconds(5));

        assertThat(gateway.sent()).isEmpty();
        assertThat(line(id)).containsEntry("status", "FAILED").containsEntry("fail_reason", "DO_NOT_CONTACT");
        JsonNode queue = body(as(consultant, get(outreach("/conversations")).param("view", "needs"))
                .andExpect(status().isOk()).andReturn());
        assertThat(queue.at("/rows")).isEmpty();
        assertThat(queue.at("/counts/needs").asInt()).isZero();
    }

    @Test
    @DisplayName("restricted while it waited, the email fails unsent; a new one is refused")
    void restrictionAtSendFailsIt() throws Exception {
        String id = send("""
                {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello"}""".formatted(priyaAddress))
                .get("id").asText();
        restrictProcessing();

        dispatcher.dispatchAt(Instant.now().plusSeconds(5));

        assertThat(gateway.sent()).isEmpty();
        assertThat(line(id)).containsEntry("status", "FAILED").containsEntry("fail_reason", "PROCESSING_RESTRICTED");
        sendExpecting(status().isConflict(), """
                {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello"}""".formatted(priyaAddress))
                .andExpect(jsonPath("$.code").value("PERSON_PROCESSING_RESTRICTED"));
    }

    @Test
    @DisplayName("a send whose outcome is unknown fails and is never sent again")
    void anUncertainSendIsNeverRetried() throws Exception {
        String id = send("""
                {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello"}""".formatted(priyaAddress))
                .get("id").asText();
        gateway.failSendsWith(new VendorException(VendorCall.of("nylas", "send"), VendorFailureKind.TIMEOUT, null));

        dispatcher.dispatchAt(Instant.now().plusSeconds(5));
        gateway.failSendsWith(null);
        dispatcher.dispatchAt(Instant.now().plusSeconds(120));

        assertThat(gateway.sent()).as("asked of the mail service once, and never again").isEmpty();
        assertThat(line(id)).containsEntry("status", "FAILED").containsEntry("fail_reason", "SEND_UNCERTAIN");
    }

    @Test
    @DisplayName("archiving the position cancels what waits there")
    void archivingCancelsWhatWaits() throws Exception {
        String id = send("""
                {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello","sendAt":"%s"}"""
                .formatted(priyaAddress, Instant.now().plus(Duration.ofDays(1)))).get("id").asText();

        as(consultant, post("/api/v1/projects/" + projectId + "/archive").contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmName\":\"Group CFO\"}")).andExpect(status().is2xxSuccessful());

        assertThat(line(id)).containsEntry("status", "CANCELLED");
    }

    @Test
    @DisplayName("an email waiting to go into a sequence's thread leaves the thread to the run: a reply still ends it")
    void aWaitingEmailLeavesTheThreadToItsRun() throws Exception {
        start(createSequence(), priyaAddress);
        dispatcher.dispatchAt(nextMondayTen());
        String thread = (String) enrollment().get("thread_id");
        send("""
                {"toAddress":"%s","replyInThread":true,"body":"Thursday?","sendAt":"%s"}"""
                .formatted(priyaAddress, Instant.now().plus(Duration.ofDays(30))));

        gateway.deliverNext(List.of(new InboundMessage("grant-" + domain, thread, priyaAddress, "their-reply-1",
                Instant.now(), "<p>Happy to talk.</p>")));
        mvc.perform(post("/api/v1/outreach/webhooks/mailbox")
                        .header("X-Nylas-Signature", RecordingMailboxGateway.VALID_SIGNATURE)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());

        assertThat(enrollment().get("status")).isEqualTo("REPLIED");
    }

    @Test
    @DisplayName("once the dispatcher has taken an email it can no longer be cancelled")
    void aClaimedEmailCannotBeCancelled() throws Exception {
        String id = send("""
                {"toAddress":"%s","subject":"Later","replyInThread":false,"body":"Hello","sendAt":"%s"}"""
                .formatted(priyaAddress, Instant.now().plus(Duration.ofHours(2)))).get("id").asText();
        jdbc.update("update app_lm_outreach_message set sending_since = now(), version = version + 1 "
                + "where id = ?::uuid", id);

        as(consultant, delete(outreach("/messages/" + id))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OUTREACH_MESSAGE_NOT_SCHEDULED"));
        assertThat(line(id)).containsEntry("status", "SCHEDULED");
    }

    @Test
    @DisplayName("only its sender cancels an email, only on its own position; a client seat writes none")
    void onlyTheSenderTouchesIt() throws Exception {
        String id = send("""
                {"toAddress":"%s","subject":"Later","replyInThread":false,"body":"Hello","sendAt":"%s"}"""
                .formatted(priyaAddress, Instant.now().plus(Duration.ofHours(2)))).get("id").asText();

        inviteAndAccept(consultant, "Omar Khalil", "omar@" + domain, "ADMIN");
        String colleague = login("omar@" + domain);
        as(colleague, delete(outreach("/messages/" + id))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OUTREACH_MESSAGE_NOT_YOURS"));

        String otherProject = body(as(consultant, post("/api/v1/projects").contentType(MediaType.APPLICATION_JSON)
                .content("{\"clientId\":\"%s\",\"positionTitle\":\"Group Treasurer\"}".formatted(clientId)))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        as(consultant, delete("/api/v1/projects/" + otherProject + "/outreach/messages/" + id))
                .andExpect(status().isNotFound());
        as(consultant, post("/api/v1/projects/" + otherProject + "/outreach/conversations/" + priya + "/messages")
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello"}"""
                        .formatted(priyaAddress)))
                .andExpect(status().isNotFound());

        String client = clientSeat();
        as(client, post(outreach("/conversations/" + priya + "/messages")).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello"}"""
                        .formatted(priyaAddress)))
                .andExpect(status().isForbidden());
        as(client, delete(outreach("/messages/" + id))).andExpect(status().isForbidden());
        assertThat(line(id)).containsEntry("status", "SCHEDULED");
    }

    @Test
    @DisplayName("an email another dispatcher gave up as uncertain, which went after all, is recorded as sent")
    void anEmailFailedAsUncertainThatWentIsSent() throws Exception {
        String id = send("""
                {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello"}""".formatted(priyaAddress))
                .get("id").asText();
        Instant now = Instant.now().plusSeconds(5);
        gateway.whileSending(() -> ownSends.failUncertainClaims(now.plus(Duration.ofMinutes(11))));

        dispatcher.dispatchAt(now);

        assertThat(gateway.sent()).hasSize(1);
        Map<String, Object> line = line(id);
        assertThat(line).containsEntry("status", "SENT").containsEntry("fail_reason", null);
        assertThat(line.get("sent_at")).isNotNull();
        assertThat(line.get("thread_id")).isNotNull();
        assertThat(candidateStatus()).isEqualTo("contacted");
    }

    @Test
    @DisplayName("an own email that went but could not be recorded still records that its footer told the person")
    void anOwnSendThatCannotBeRecordedStillTells() throws Exception {
        as(consultant, put("/api/v1/workspace/candidate-privacy").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@%s",
                         "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"legitimate_interest"}
                        """.formatted(domain)))
                .andExpect(status().isOk());
        String id = send("""
                {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello"}"""
                .formatted(priyaAddress)).get("id").asText();

        Instant now = Instant.now().plusSeconds(5);
        SendRecordFailure.during(jdbc, () -> dispatcher.dispatchAt(now));

        assertThat(gateway.sent()).hasSize(1);
        assertThat(line(id)).containsEntry("status", "SENT");
        assertThat(jdbc.queryForObject("select p.privacy_notice_channel from app_lm_person p join "
                + "app_lm_project_candidate c on c.person_id = p.id where c.id = ?::uuid", String.class, priya))
                .isEqualTo("OUTREACH_EMAIL");
        assertThat(activityKinds()).contains("PRIVACY_NOTICE_SENT").doesNotContain("EMAIL_SENT");
    }

    @Test
    @DisplayName("the last-resort record of a delivered email holds even over a line already failed")
    void theLastResortRecordHolds() throws Exception {
        String id = send("""
                {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello","sendAt":"%s"}"""
                .formatted(priyaAddress, Instant.now().plus(Duration.ofHours(2)))).get("id").asText();
        jdbc.update("update app_lm_outreach_message set status = 'FAILED', fail_reason = 'SEND_UNCERTAIN' "
                + "where id = ?::uuid", id);

        TestWorkspaceScopes.inWorkspaceOfRow(jdbc, "app_lm_outreach_message", java.util.UUID.fromString(id),
                () -> claims.recordDelivered(java.util.UUID.fromString(id),
                        new SentEmail("delivered-1", "thread-delivered-1"), MailboxGatewayKind.NYLAS, Instant.now()));

        assertThat(line(id)).containsEntry("status", "SENT").containsEntry("fail_reason", null)
                .containsEntry("provider_message_id", "delivered-1")
                .containsEntry("thread_id", "thread-delivered-1").containsEntry("thread_gateway", "NYLAS");
    }

    @Test
    @DisplayName("an email whose sender has left the position since fails unsent")
    void aSenderWhoLeftSendsNothing() throws Exception {
        String saraEmail = "sara@" + domain;
        inviteAndAccept(consultant, "Sara Nasser", saraEmail, "MEMBER");
        String memberId = memberIdOf(consultant, saraEmail);
        as(consultant, put("/api/v1/projects/" + projectId + "/members/" + memberId)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"RESEARCHER\"}"))
                .andExpect(status().isOk());
        String sara = login(saraEmail);
        gateway.grant(new GrantedMailbox("grant-sara-" + domain, "sara@firm.example", "google"));
        connectMailbox(sara);
        Instant later = Instant.now().plus(Duration.ofHours(2));
        String id = body(as(sara, post(outreach("/conversations/" + priya + "/messages"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"toAddress":"%s","subject":"Hi","replyInThread":false,"body":"Hello","sendAt":"%s"}"""
                        .formatted(priyaAddress, later)))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();

        as(consultant, delete("/api/v1/projects/" + projectId + "/members/" + memberId))
                .andExpect(status().isOk());
        dispatcher.dispatchAt(later.plusSeconds(60));

        assertThat(gateway.sent()).isEmpty();
        assertThat(line(id)).containsEntry("status", "FAILED").containsEntry("fail_reason", "SENDER_WITHOUT_ACCESS");
    }

    @Test
    @DisplayName("after a reconnect at another address a reply waiting for its thread fails, a first email goes "
            + "from the new address")
    void aReconnectElsewhereMovesOnlyTheThread() throws Exception {
        send("""
                {"toAddress":"%s","subject":"A conversation","replyInThread":false,"body":"Hello"}"""
                .formatted(priyaAddress));
        dispatcher.dispatchAt(Instant.now().plusSeconds(5));
        Instant later = Instant.now().plus(Duration.ofHours(2));
        String reply = send("""
                {"toAddress":"%s","replyInThread":true,"body":"Thursday?","sendAt":"%s"}"""
                .formatted(priyaAddress, later)).get("id").asText();
        String first = send("""
                {"toAddress":"%s","subject":"Another","replyInThread":false,"body":"Hello","sendAt":"%s"}"""
                .formatted(priyaAddress, later)).get("id").asText();

        gateway.grant(new GrantedMailbox("grant-moved-" + domain, "yara.haddad@firm.example", "google"));
        connectMailbox(consultant);
        dispatcher.dispatchAt(later.plusSeconds(60));

        assertThat(line(reply)).containsEntry("status", "FAILED").containsEntry("fail_reason", "MAILBOX_MOVED");
        assertThat(line(first)).containsEntry("status", "SENT")
                .containsEntry("from_address", "yara.haddad@firm.example");
    }

    @Test
    @DisplayName("the composer carries this executive's variable values, the blank ones as null")
    void theComposerCarriesTheValues() throws Exception {
        JsonNode tokens = conversation().at("/composer/tokens");
        assertThat(tokens.get("firstName").asText()).isEqualTo("Priya");
        assertThat(tokens.get("currentTitle").asText()).isEqualTo("Chief Financial Officer");
        assertThat(tokens.get("currentCompany").asText()).isEqualTo("Target Group");
        assertThat(tokens.get("positionTitle").asText()).isEqualTo("Group CFO");
        assertThat(tokens.get("senderFirstName").asText()).isEqualTo("Yara");
        assertThat(tokens.get("location").isNull()).isTrue();
    }

    @Test
    @DisplayName("a variable with no value and no fallback refuses the email and names it; nothing is written")
    void aBlankVariableIsRefused() throws Exception {
        MvcResult refused = sendExpecting(status().isConflict(), """
                {"toAddress":"%s","subject":"Hello","replyInThread":false,"body":"Hi {{firstName}}, in {{location}}?"}"""
                .formatted(priyaAddress)).andReturn();
        assertThat(codeOf(refused)).isEqualTo("OUTREACH_TOKENS_UNFILLED");
        assertThat(body(refused).get("tokens").toString()).isEqualTo("[\"location\"]");
        assertThat(jdbc.queryForObject("select count(*) from app_lm_outreach_message where candidate_id = ?::uuid",
                Integer.class, priya)).isZero();
    }

    @Test
    @DisplayName("a fallback stands in for a blank value, and a new email's subject is filled on one line")
    void aFallbackAndASubjectAreFilled() throws Exception {
        send("""
                {"toAddress":"%s","subject":"{{firstName}}, a {{positionTitle}} question","replyInThread":false,
                 "body":"Are you still in {{location|the region}}?"}""".formatted(priyaAddress));
        dispatcher.dispatchAt(Instant.now().plusSeconds(5));
        OutgoingEmail email = gateway.sent().getLast().email();
        assertThat(email.subject()).isEqualTo("Priya, a Group CFO question");
        assertThat(email.htmlBody()).contains("Are you still in the region?").doesNotContain("{{");
    }

    @Test
    @DisplayName("an unknown variable and the opener are refused at send, named in the order written")
    void anUnknownVariableIsRefused() throws Exception {
        MvcResult refused = sendExpecting(status().isConflict(), """
                {"toAddress":"%s","subject":"Hi {{fristName}}","replyInThread":false,"body":"{{opener}} {{firstName}}"}"""
                .formatted(priyaAddress)).andReturn();
        assertThat(codeOf(refused)).isEqualTo("OUTREACH_TOKENS_UNFILLED");
        assertThat(body(refused).get("tokens").toString()).isEqualTo("[\"fristName\",\"opener\"]");
    }

    @Test
    @DisplayName("an email records the template it came from, only one the sender may see; deleting it leaves the email")
    void anEmailRecordsItsTemplate() throws Exception {
        JsonNode template = body(as(consultant, post("/api/v1/me/email-templates").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Intro\",\"body\":\"Hi {{firstName}}\"}"))
                .andExpect(status().isCreated()).andReturn());
        String templateId = template.get("id").asText();
        String otherEmail = "rita@" + domain;
        createWorkspace(verifiedUser("Rita Rival", otherEmail), "Rival Own Email Partners");
        String rival = login(otherEmail);
        String foreignId = body(as(rival, post("/api/v1/me/email-templates").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Theirs\",\"body\":\"Hi\",\"shared\":true}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();

        JsonNode fromOwn = send("""
                {"toAddress":"%s","subject":"Hello","replyInThread":false,"body":"Hi {{firstName}}","templateId":"%s"}"""
                .formatted(priyaAddress, templateId));
        JsonNode fromForeign = send("""
                {"toAddress":"%s","subject":"Hello","replyInThread":false,"body":"Hi","templateId":"%s"}"""
                .formatted(priyaAddress, foreignId));
        assertThat(line(fromOwn.get("id").asText()).get("template_id")).hasToString(templateId);
        assertThat(line(fromForeign.get("id").asText()).get("template_id")).isNull();

        JsonNode listed = body(as(consultant, get("/api/v1/me/email-templates")).andExpect(status().isOk()).andReturn());
        assertThat(listed.get("recentlyUsed").toString()).isEqualTo("[\"" + templateId + "\"]");

        as(consultant, delete("/api/v1/me/email-templates/" + templateId).param("version", "0"))
                .andExpect(status().isNoContent());
        assertThat(line(fromOwn.get("id").asText()).get("template_id")).isNull();
        assertThat(line(fromOwn.get("id").asText())).containsEntry("status", "SCHEDULED");
    }

    private JsonNode send(String json) throws Exception {
        return body(sendExpecting(status().isCreated(), json).andReturn());
    }

    private ResultActions sendExpecting(org.springframework.test.web.servlet.ResultMatcher expected, String json)
            throws Exception {
        return as(consultant, post(outreach("/conversations/" + priya + "/messages"))
                .contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(expected);
    }

    private String clientSeat() throws Exception {
        String clientEmail = "client@own-email-client-" + domain;
        as(consultant, post("/api/v1/projects/" + projectId + "/representatives/invitations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName":"A Client","position":"Chair","email":"%s"}
                        """.formatted(clientEmail)))
                .andExpect(status().isOk());
        return body(mvc.perform(post("/api/v1/onboarding/accept-invitation-signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"A Client","password":"%s","termsAccepted":true}
                                """.formatted(email.latestTokenFor(clientEmail), PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn()).get("accessToken").asText();
    }

    private JsonNode conversation() throws Exception {
        return body(as(consultant, get(outreach("/conversations/" + priya))).andExpect(status().isOk()).andReturn());
    }

    private JsonNode mailbox() throws Exception {
        return body(as(consultant, get("/api/v1/outreach/mailbox")).andExpect(status().isOk()).andReturn())
                .get("connection");
    }

    private void markDoNotContact() throws Exception {
        String personId = jdbc.queryForObject("select person_id::text from app_lm_project_candidate where id = ?::uuid",
                String.class, priya);
        as(consultant, put("/api/v1/candidates/" + personId + "/do-not-contact")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"doNotContact\":true,\"reason\":\"Asked not to be approached.\"}"))
                .andExpect(status().is2xxSuccessful());
    }

    private void restrictProcessing() throws Exception {
        String personId = jdbc.queryForObject("select person_id::text from app_lm_project_candidate where id = ?::uuid",
                String.class, priya);
        as(consultant, put("/api/v1/candidates/" + personId + "/processing-restriction")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"restricted\":true,\"reason\":\"Asked what we hold about them.\"}"))
                .andExpect(status().isOk());
    }

    private Map<String, Object> line(String id) {
        return jdbc.queryForMap("select * from app_lm_outreach_message where id = ?::uuid", id);
    }

    private Map<String, Object> enrollment() {
        return jdbc.queryForMap("select * from app_lm_outreach_enrollment where candidate_id = ?::uuid", priya);
    }

    private int openReplyTasks() {
        return jdbc.queryForObject("select count(*) from app_lm_task t join app_lm_project_candidate c "
                + "on c.person_id = t.person_id and c.project_id = t.project_id where c.id = ?::uuid "
                + "and t.rule = 'REPLY' and t.status = 'OPEN'", Integer.class, priya);
    }

    private List<String> activityKinds() {
        return jdbc.queryForList("select a.kind from app_lm_person_activity a join app_lm_project_candidate c "
                + "on c.person_id = a.person_id where c.id = ?::uuid order by a.occurred_at, a.id", String.class, priya);
    }

    private String candidateStatus() throws Exception {
        return body(as(consultant, get("/api/v1/projects/" + projectId + "/candidates/" + priya)).andReturn())
                .get("status").asText();
    }

    private static Instant nextMondayTen() {
        java.time.ZoneId dubai = java.time.ZoneId.of("Asia/Dubai");
        return java.time.LocalDate.now(dubai).plusWeeks(1)
                .with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.MONDAY))
                .atTime(java.time.LocalTime.of(10, 0)).atZone(dubai).toInstant();
    }

    private ResultActions as(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private String outreach(String path) {
        return "/api/v1/projects/" + projectId + "/outreach" + path;
    }

    private void start(String sequenceId, String toAddress) throws Exception {
        as(consultant, post(outreach("/sequences/" + sequenceId + "/enrollments"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"people":[{"candidateId":"%s","toAddress":"%s","opener":null,"openerEdited":false}]}"""
                        .formatted(priya, toAddress)))
                .andExpect(status().isCreated());
    }

    private String createSequence() throws Exception {
        return body(as(consultant, post(outreach("/sequences")).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"First approach","steps":[
                          {"delayWorkingDays":0,"subject":"Confidential: {{positionTitle}}","body":"Hi {{firstName}}."},
                          {"delayWorkingDays":3,"body":"Following up, {{firstName}}."}]}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private String executive(String fullName, String emailAddress) throws Exception {
        String slug = fullName.toLowerCase().replace(' ', '-') + "-" + emailAddress.hashCode();
        return body(as(consultant, post("/api/v1/projects/" + projectId + "/candidates")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName":"%s","title":"Chief Financial Officer","employerName":"Target Group",
                         "linkedinUrl":"https://www.linkedin.com/in/%s","email":"%s"}
                        """.formatted(fullName, slug, emailAddress)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private void connectMailbox(String token) throws Exception {
        MvcResult started = as(token, post("/api/v1/outreach/mailbox/connect")
                .contentType(MediaType.APPLICATION_JSON).content("{\"provider\":\"google\"}"))
                .andExpect(status().isOk())
                .andReturn();
        URI authorization = URI.create(body(started).get("authorizationUrl").asText());
        String state = UriComponentsBuilder.fromUri(authorization).build().getQueryParams().getFirst("state");
        Cookie cookie = started.getResponse().getCookie("lm_mailbox_connect");
        mvc.perform(get("/api/v1/outreach/mailbox/callback").param("state", state).param("code", "code-1")
                        .cookie(cookie))
                .andExpect(status().isFound());
    }
}
