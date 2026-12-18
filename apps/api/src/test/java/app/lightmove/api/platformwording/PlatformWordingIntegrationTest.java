package app.lightmove.api.platformwording;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.confidentialreport.constant.ReportAccent;
import app.lightmove.api.confidentialreport.constant.ReportLabel;
import app.lightmove.api.confidentialreport.service.ReportLabels;
import app.lightmove.api.confidentialreport.service.StandardReportTemplate;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.email.constant.EmailWording;
import app.lightmove.api.core.email.model.EmailMessage;
import app.lightmove.api.core.email.service.EmailTemplates;
import app.lightmove.api.core.reload.PlatformConfigReload;
import app.lightmove.api.core.wording.WordingFixtures;
import app.lightmove.api.core.wording.service.Wording;
import app.lightmove.api.positiontemplate.PositionTemplateFlowSupport;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** The wording a super admin drafts, publishes and rolls back, and what every reader is then given. */
@IntegrationTest
class PlatformWordingIntegrationTest extends PositionTemplateFlowSupport {

    private static final String WORDING = "/api/v1/platform/wording";
    private static final String TOAST = "test.positions.archivedToast";
    private static final String EMPTY = "test.positions.emptyBody";
    private static final String CLIENTS = "test.clients.emptyBody";
    private static final String EMAIL = "test.email.invitationBody";
    private static final String CONTACT = "test.privacy.contactHelp";
    private static final String DETAILS_HEADING = ReportLabel.DETAILS_HEADING.key();
    private static final String LOCATION = ReportLabel.DETAIL_LOCATION.key();
    private static final String VERIFY_SUBJECT = EmailWording.VERIFICATION_SUBJECT.key();
    private static final String VERIFY_BODY = EmailWording.VERIFICATION_BODY.key();
    private static final String DRAFT = """
            {"text":%s,"note":"%s"}
            """;

    @Autowired Wording wording;
    @Autowired PlatformConfigReload reload;
    @Autowired StandardReportTemplate standardTemplate;
    @Autowired ReportLabels reportLabels;
    @Autowired EmailTemplates emailTemplates;

    @BeforeEach
    @AfterEach
    void serveTheShippedWordingAgain() {
        WordingFixtures.serveShippedWording(db);
        wording.reload();
    }

    @Test
    @DisplayName("with nothing published every text is listed on its shipped wording, release 1 live")
    void listsEveryTextOnItsShippedWording() throws Exception {
        JsonNode list = getJson(superAdmin(), WORDING + "/entries");

        assertThat(list.get("liveVersion").asInt()).isEqualTo(1);
        JsonNode toast = entryOf(list, TOAST);
        assertThat(toast.get("page").asString()).isEqualTo("Positions");
        assertThat(toast.get("area").asString()).isEqualTo("Archive");
        assertThat(toast.get("kind").asString()).isEqualTo("toast");
        assertThat(toast.get("surface").asString()).isEqualTo("SCREENS");
        assertThat(toast.get("status").asString()).isEqualTo("SHIPPED");
        assertThat(toast.get("servedText").asString()).isEqualTo("{name} archived. It stays in Reports.");
        assertThat(toast.get("liveText").isNull()).isTrue();
        assertThat(toast.get("placeholders").get(0).asString()).isEqualTo("name");
        assertThat(toast.get("maxLength").asInt()).isEqualTo(200);
        assertThat(toast.get("draft").isNull()).isTrue();
        assertThat(entryOf(list, EMAIL).get("surface").asString()).isEqualTo("EMAILS");
    }

    @Test
    @DisplayName("a draft changes nothing anyone reads; publishing serves it to screens and the server alike")
    void aDraftServesOnceItIsPublished() throws Exception {
        String admin = superAdmin();

        JsonNode drafted = expect(200, putJson(admin, draftOf(TOAST),
                DRAFT.formatted("\"{name} is archived. You'll still find it in Reports.\"", "Matches Reports")));
        assertThat(drafted.get("draft").get("text").asString())
                .isEqualTo("{name} is archived. You'll still find it in Reports.");
        assertThat(drafted.get("draft").get("updatedBy").asString()).isEqualTo("Alok Kumar");
        assertThat(drafted.get("status").asString()).isEqualTo("SHIPPED");
        assertThat(bundle().get("texts").size()).isZero();

        JsonNode release = expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Toast reads as Reports\"}"));
        assertThat(release.get("version").asInt()).isEqualTo(2);
        assertThat(release.get("live").asBoolean()).isTrue();
        assertThat(release.get("publishedBy").asString()).isEqualTo("Alok Kumar");
        assertThat(release.get("changes").get(0).get("from").asString())
                .isEqualTo("{name} archived. It stays in Reports.");
        reload.recheck();

        assertThat(bundle().get("texts").get(TOAST).asString())
                .isEqualTo("{name} is archived. You'll still find it in Reports.");
        assertThat(wording.text(TOAST, Map.of("name", "VP Finance")))
                .isEqualTo("VP Finance is archived. You'll still find it in Reports.");
        JsonNode toast = entryOf(getJson(admin, WORDING + "/entries"), TOAST);
        assertThat(toast.get("status").asString()).isEqualTo("EDITED");
        assertThat(toast.get("draft").isNull()).isTrue();
        assertThat(toast.get("lastChangedVersion").asInt()).isEqualTo(2);
        assertThat(getJson(admin, WORDING + "/entries/" + TOAST + "/history").get(0).get("note").asString())
                .isEqualTo("Toast reads as Reports");
    }

    @Test
    @DisplayName("an earlier release can be put back, and the later one put live again")
    void aReleaseRollsBackAndForward() throws Exception {
        String admin = superAdmin();
        expect(200, putJson(admin, draftOf(EMPTY), DRAFT.formatted("\"Positions you're seated on show here.\"", "")));
        expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Shorter\"}"));

        JsonNode back = expect(200, putJson(admin, WORDING + "/live", "{\"version\":1,\"reason\":\"Too terse\"}"));
        reload.recheck();
        assertThat(back.get("live").asBoolean()).isTrue();
        assertThat(wording.text(EMPTY)).startsWith("Positions you're on appear here.");
        assertThat(bundle().get("version").asInt()).isEqualTo(1);

        expect(200, putJson(admin, WORDING + "/live", "{\"version\":2,\"reason\":\"It was fine\"}"));
        reload.recheck();
        assertThat(wording.text(EMPTY)).isEqualTo("Positions you're seated on show here.");
        expectRefused(409, "WORDING_ALREADY_LIVE",
                putJson(admin, WORDING + "/live", "{\"version\":2,\"reason\":\"Again\"}"));
        expectRefused(404, "NOT_FOUND", putJson(admin, WORDING + "/live", "{\"version\":9,\"reason\":\"None\"}"));
        JsonNode releases = getJson(admin, WORDING + "/releases");
        assertThat(releases.get(0).get("version").asInt()).isEqualTo(2);
        assertThat(releases.get(0).get("live").asBoolean()).isTrue();
        assertThat(releases.get(1).get("publishedBy").isNull()).isTrue();
    }

    @Test
    @DisplayName("an edit must keep its placeholders, stay plain, carry no link or never-on-screen word, and fit")
    void anEditThatWouldBreakTheSentenceIsRefused() throws Exception {
        String admin = superAdmin();

        expectRefused(400, "WORDING_PLACEHOLDERS_CHANGED",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"This position is archived.\"", "")));
        expectRefused(400, "WORDING_PLACEHOLDERS_CHANGED",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} archived by {who}.\"", "")));
        expectRefused(400, "WORDING_PLACEHOLDERS_CHANGED",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} archived {.\"", "")));
        expectRefused(400, "WORDING_PLACEHOLDERS_CHANGED",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name, plural, other {Archived}}\"", "")));
        expectRefused(400, "WORDING_PLACEHOLDERS_CHANGED",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} archived } there.\"", "")));
        expectRefused(400, "WORDING_FORBIDDEN_WORD",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} archived through nylas.\"", "")));
        expectRefused(400, "VALIDATION_FAILED",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} archived. See <b>Reports</b>.\"", "")));
        expectRefused(400, "VALIDATION_FAILED",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} archived. See https://evil.example\"", "")));
        expectRefused(400, "VALIDATION_FAILED",
                putJson(admin, draftOf(DETAILS_HEADING), DRAFT.formatted("\"Profile\\uFFFE\"", "")));
        expectRefused(400, "VALIDATION_FAILED",
                putJson(admin, draftOf(DETAILS_HEADING), DRAFT.formatted("\"" + "Profile ".repeat(11) + "\"", "")));
        expectRefused(400, "VALIDATION_FAILED",
                putJson(admin, draftOf(CLIENTS), DRAFT.formatted("\"" + "No {units} yet. ".repeat(8) + "\"", "")));
        expectRefused(400, "VALIDATION_FAILED",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} archived. It stays in Reports.\"", "")));
        expectRefused(404, "NOT_FOUND",
                putJson(admin, draftOf("test.no.such.text"), DRAFT.formatted("\"Anything\"", "")));
        assertThat(entryOf(getJson(admin, WORDING + "/entries"), TOAST).get("draft").isNull()).isTrue();
    }

    @Test
    @DisplayName("a draft back to the shipped text is published as a reset, and discarding a draft keeps the live text")
    void resetAndDiscard() throws Exception {
        String admin = superAdmin();
        expect(200, putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} is archived.\"", "")));
        expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Shorter\"}"));

        JsonNode reset = expect(200, putJson(admin, draftOf(TOAST), DRAFT.formatted("null", "Back to what shipped")));
        assertThat(reset.get("draft").get("text").isNull()).isTrue();
        expect(200, putJson(admin, draftOf(EMPTY), DRAFT.formatted("\"Nothing here yet.\"", "")));
        JsonNode discarded = expect(200, mvc.perform(delete(draftOf(EMPTY)).header("Authorization", bearer(admin)))
                .andReturn());
        assertThat(discarded.get("draft").isNull()).isTrue();
        expectRefused(404, "NOT_FOUND",
                mvc.perform(delete(draftOf(EMPTY)).header("Authorization", bearer(admin))).andReturn());

        expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Back\"}"));
        reload.recheck();
        assertThat(wording.text(TOAST)).isEqualTo("{name} archived. It stays in Reports.");
        assertThat(wording.text(EMPTY)).startsWith("Positions you're on appear here.");
        expectRefused(409, "WORDING_NOTHING_TO_PUBLISH",
                postJson(admin, WORDING + "/releases", "{\"note\":\"Nothing\"}"));
    }

    @Test
    @DisplayName("a draft written against shipped text a release has since changed is not published")
    void anOutdatedDraftIsRefused() throws Exception {
        String admin = superAdmin();
        db.update("""
                INSERT INTO app_lm_platform_wording_draft (key, text, shipped_sha256)
                VALUES (?, '{name} is gone.', repeat('0', 64))
                """, TOAST);

        assertThat(entryOf(getJson(admin, WORDING + "/entries"), TOAST).get("draft").get("outdated").asBoolean())
                .isTrue();
        expectRefused(409, "WORDING_DRAFT_OUTDATED", postJson(admin, WORDING + "/releases", "{\"note\":\"Try\"}"));
    }

    @Test
    @DisplayName("an edit whose placeholders no longer match the shipped text is set aside, and the shipped text serves")
    void anEditTheShippedTextOutgrewIsSetAside() throws Exception {
        db.update("""
                INSERT INTO app_lm_platform_wording_release (version, overrides, changes, note)
                VALUES (2, jsonb_build_object(?::text, jsonb_build_object('text', 'Archived.', 'shippedSha256', 'x')),
                        '[]'::jsonb, 'Published before the toast named its position')
                """, TOAST);
        db.update("UPDATE app_lm_platform_wording_label SET version = 2");
        wording.reload();

        assertThat(wording.text(TOAST)).isEqualTo("{name} archived. It stays in Reports.");
        assertThat(bundle().get("texts").has(TOAST)).isFalse();
        JsonNode toast = entryOf(getJson(superAdmin(), WORDING + "/entries"), TOAST);
        assertThat(toast.get("status").asString()).isEqualTo("EDIT_SET_ASIDE");
        assertThat(toast.get("liveText").asString()).isEqualTo("Archived.");
    }

    @Test
    @DisplayName("the screens' bundle is open to anyone, leaves emails out, and answers an unchanged copy with 304")
    void theBundleIsPublicAndRevalidates() throws Exception {
        String admin = superAdmin();
        expect(200, putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} is archived.\"", "")));
        expect(200, putJson(admin, draftOf(EMAIL), DRAFT.formatted("\"{inviter} invited you to {workspace}.\"", "")));
        expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Two\"}"));
        reload.recheck();

        MvcResult first = mvc.perform(get("/api/v1/wording")).andReturn();
        assertThat(first.getResponse().getStatus()).isEqualTo(200);
        assertThat(first.getResponse().getHeader("Cache-Control")).contains("no-cache");
        JsonNode texts = body(first).get("texts");
        assertThat(texts.get(TOAST).asString()).isEqualTo("{name} is archived.");
        assertThat(texts.has(EMAIL)).isFalse();
        assertThat(wording.text(EMAIL)).isEqualTo("{inviter} invited you to {workspace}.");

        String tag = first.getResponse().getHeader("ETag");
        MvcResult again = mvc.perform(get("/api/v1/wording").header("If-None-Match", tag)).andReturn();
        assertThat(again.getResponse().getStatus()).isEqualTo(304);
        assertThat(again.getResponse().getContentAsString()).isEmpty();
        assertThat(again.getResponse().getHeader("ETag")).isEqualTo(tag);
        assertThat(again.getResponse().getHeader("Cache-Control")).contains("no-cache");
        assertThat(mvc.perform(get("/api/v1/wording").header("If-None-Match", "\"stale\", W/" + tag))
                .andReturn().getResponse().getStatus()).isEqualTo(304);
    }

    @Test
    @DisplayName("a published report label is in the next report drawn, the template's heading and a row alike")
    void aPublishedReportLabelReachesTheReport() throws Exception {
        String admin = superAdmin();
        assertThat(entryOf(getJson(admin, WORDING + "/entries"), DETAILS_HEADING).get("surface").asString())
                .isEqualTo("REPORTS");
        expect(200, putJson(admin, draftOf(DETAILS_HEADING), DRAFT.formatted("\"Profile\"", "Shorter")));
        expect(200, putJson(admin, draftOf(LOCATION), DRAFT.formatted("\"Based in\"", "")));
        expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Report labels\"}"));
        reload.recheck();

        String body = new String(DocxPackage.read(standardTemplate.branded(ReportAccent.DEFAULT))
                .part(DocxPackage.DOCUMENT).orElseThrow(), StandardCharsets.UTF_8);
        assertThat(body).contains("{{#details}}Profile<").doesNotContain("Candidate details");
        assertThat(reportLabels.text(ReportLabel.DETAIL_LOCATION)).isEqualTo("Based in");
        assertThat(bundle().get("texts").has(DETAILS_HEADING)).isFalse();
    }

    @Test
    @DisplayName("a published email edit is in the next email sent, its placeholder filled and its words escaped")
    void aPublishedEmailEditReachesTheEmailSent() throws Exception {
        String admin = superAdmin();
        assertThat(entryOf(getJson(admin, WORDING + "/entries"), VERIFY_BODY).get("surface").asString())
                .isEqualTo("EMAILS");
        expect(200, putJson(admin, draftOf(VERIFY_SUBJECT), DRAFT.formatted("\"Confirm your email for Uncava\"", "")));
        expect(200, putJson(admin, draftOf(VERIFY_BODY),
                DRAFT.formatted("\"Hi {firstName} — confirm this address & you are 100% set up.\"", "Shorter")));
        expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Verification email\"}"));
        reload.recheck();

        EmailMessage email = emailTemplates.buildVerificationEmail("nadia@example.com", "Nadia Haddad", "https://x.test/v");
        assertThat(email.subject()).isEqualTo("Confirm your email for Uncava");
        assertThat(email.textBody()).contains("Hi Nadia — confirm this address & you are 100% set up.");
        assertThat(email.htmlBody()).contains("Hi Nadia — confirm this address &amp; you are 100% set up.");
        assertThat(bundle().get("texts").has(VERIFY_BODY)).isFalse();
    }

    @Test
    @DisplayName("a link or an address is refused however it is spelled, unless the shipped text already carries it")
    void linksAreRefusedInAnySpelling() throws Exception {
        String admin = superAdmin();

        for (String sneaky : List.of("Confirm at uncava-login.xyz/verify.", "Write to help@evil.xyz today.",
                "Go to http:evil", "Archived\u200b now.")) {
            expectRefused(400, "VALIDATION_FAILED",
                    putJson(admin, draftOf(EMPTY), DRAFT.formatted(json.writeValueAsString(sneaky), "")));
        }
        expect(200, putJson(admin, draftOf(CONTACT),
                DRAFT.formatted("\"If anything here is wrong, write to privacy@uncava.example and we will fix it.\"", "")));
        expect(200, putJson(admin, draftOf(EMPTY), DRAFT.formatted("\"Nothing here yet, e.g. no positions.\"", "")));
        expect(200, putJson(admin, draftOf("test.settings.enrichmentHelp"),
                DRAFT.formatted("\"Untick enrichment so new profiles are not filled in.\"", "")));
        expectRefused(400, "WORDING_FORBIDDEN_WORD", putJson(admin, draftOf("test.settings.enrichmentHelp"),
                DRAFT.formatted("\"Untick enrichment so Nylas stops filling profiles in.\"", "")));
        expectRefused(400, "WORDING_FORBIDDEN_WORD", putJson(admin, draftOf("test.settings.calendarHelp"),
                DRAFT.formatted("\"Calendars sync through Nylas, and enrichment fills in the rest.\"", "")));
        expect(200, putJson(admin, draftOf("test.templates.tagsUnpaired"),
                DRAFT.formatted("\"Every {{#…}} needs its {{/…}}. Fix the tags and upload it again.\"", "")));
    }

    @Test
    @DisplayName("drafts that each already say what serves are refused by name, not as no drafts at all")
    void draftsThatChangeNothingAreNamed() throws Exception {
        String admin = superAdmin();
        expect(200, putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} is archived.\"", "")));
        expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Shorter\"}"));
        expect(200, putJson(admin, draftOf(TOAST), DRAFT.formatted("null", "Back to what shipped")));
        expect(200, putJson(admin, WORDING + "/live", "{\"version\":1,\"reason\":\"Shipped again\"}"));

        MvcResult refused = postJson(admin, WORDING + "/releases", "{\"note\":\"Nothing new\"}");

        assertThat(refused.getResponse().getStatus()).isEqualTo(409);
        JsonNode problem = body(refused);
        assertThat(problem.get("code").asString()).isEqualTo("WORDING_DRAFTS_CHANGE_NOTHING");
        assertThat(problem.get("keys").get(0).asString()).isEqualTo(TOAST);
    }

    @Test
    @DisplayName("an earlier release with wording today's rules refuse is not put live, and names the texts")
    void aReleaseTheRulesNowRefuseStaysDown() throws Exception {
        db.update("""
                INSERT INTO app_lm_platform_wording_release (version, overrides, changes, note)
                VALUES (2, jsonb_build_object(?::text, jsonb_build_object('text', 'Untick enrichment via Apollo.',
                        'shippedSha256', 'x')), '[]'::jsonb, 'Published before Apollo was never on screen')
                """, "test.settings.enrichmentHelp");
        wording.reload();

        MvcResult refused = putJson(superAdmin(), WORDING + "/live", "{\"version\":2,\"reason\":\"Back\"}");

        assertThat(refused.getResponse().getStatus()).isEqualTo(409);
        JsonNode problem = body(refused);
        assertThat(problem.get("code").asString()).isEqualTo("WORDING_RELEASE_BREAKS_RULES");
        assertThat(problem.get("keys").get(0).asString()).isEqualTo("test.settings.enrichmentHelp");
        assertThat(bundle().get("version").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("an edit the rules now refuse that already serves does not hold up a roll back")
    void aRollBackOverAnEditAlreadyServingGoesThrough() throws Exception {
        db.update("""
                INSERT INTO app_lm_platform_wording_release (version, overrides, changes, note)
                VALUES (2, jsonb_build_object(?::text, jsonb_build_object('text', 'Untick enrichment via Apollo.',
                        'shippedSha256', 'x')), '[]'::jsonb, 'Published before Apollo was never on screen'),
                       (3, jsonb_build_object(?::text, jsonb_build_object('text', 'Untick enrichment via Apollo.',
                        'shippedSha256', 'x'), ?::text, jsonb_build_object('text', '{name} is archived.',
                        'shippedSha256', 'x')), '[]'::jsonb, 'And a toast')
                """, "test.settings.enrichmentHelp", "test.settings.enrichmentHelp", TOAST);
        db.update("UPDATE app_lm_platform_wording_label SET version = 3");
        wording.reload();

        expect(200, putJson(superAdmin(), WORDING + "/live", "{\"version\":2,\"reason\":\"The toast read badly\"}"));
    }

    @Test
    @DisplayName("a draft of a text the release no longer ships can be discarded, and a publish drops it")
    void aDraftOfADroppedTextNeverBlocksPublishing() throws Exception {
        String admin = superAdmin();
        db.update("""
                INSERT INTO app_lm_platform_wording_draft (key, text, shipped_sha256)
                VALUES ('test.no.longer.shipped', 'Gone.', repeat('0', 64)), ('test.also.gone', 'Gone too.', repeat('0', 64))
                """);

        assertThat(mvc.perform(delete(draftOf("test.no.longer.shipped")).header("Authorization", bearer(admin)))
                .andReturn().getResponse().getStatus()).isEqualTo(204);
        expect(200, putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} is archived.\"", "")));
        expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"With a stray draft\"}"));

        assertThat(db.queryForObject("SELECT count(*) FROM app_lm_platform_wording_draft", Integer.class)).isZero();
    }

    @Test
    @DisplayName("a publish after a roll back builds on the release that serves, not the one rolled back from")
    void aPublishAfterARollBackBuildsOnTheLiveRelease() throws Exception {
        String admin = superAdmin();
        expect(200, putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} is archived.\"", "")));
        expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Toast\"}"));
        expect(200, putJson(admin, draftOf(EMPTY), DRAFT.formatted("\"Nothing here yet.\"", "")));
        expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Empty state\"}"));
        expect(200, putJson(admin, WORDING + "/live", "{\"version\":2,\"reason\":\"Empty state read badly\"}"));

        expect(200, putJson(admin, draftOf(CLIENTS), DRAFT.formatted("\"No {units} yet.\"", "")));
        JsonNode release = expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Clients\"}"));
        reload.recheck();

        assertThat(release.get("version").asInt()).isEqualTo(4);
        assertThat(wording.text(TOAST)).isEqualTo("{name} is archived.");
        assertThat(wording.text(CLIENTS)).isEqualTo("No {units} yet.");
        assertThat(wording.text(EMPTY)).startsWith("Positions you're on appear here.");
    }

    @Test
    @DisplayName("an edit the shipped text moved under can be saved again as it is, which publishes it as checked")
    void anEditCanBeCheckedAgainstANewShippedText() throws Exception {
        db.update("""
                INSERT INTO app_lm_platform_wording_release (version, overrides, changes, note)
                VALUES (2, jsonb_build_object(?::text, jsonb_build_object('text', '{name} is archived.',
                        'shippedSha256', 'written-against-an-older-text')), '[]'::jsonb, 'Before the toast changed')
                """, TOAST);
        db.update("UPDATE app_lm_platform_wording_label SET version = 2");
        wording.reload();
        String admin = superAdmin();
        assertThat(entryOf(getJson(admin, WORDING + "/entries"), TOAST).get("status").asString())
                .isEqualTo("SHIPPED_TEXT_CHANGED");

        expect(200, putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} is archived.\"", "Still right")));
        JsonNode release = expect(201, postJson(admin, WORDING + "/releases", "{\"note\":\"Checked\"}"));

        assertThat(release.get("changes").get(0).get("to").asString()).isEqualTo("{name} is archived.");
        assertThat(entryOf(getJson(admin, WORDING + "/entries"), TOAST).get("status").asString()).isEqualTo("EDITED");
    }

    @Test
    @DisplayName("with the release unreadable the bundle answers 503, so a browser keeps the copy it holds")
    void anUnreadableReleaseIsNotServedAsAnEmptyBundle() throws Exception {
        db.execute("ALTER TABLE app_lm_platform_wording_release RENAME TO app_lm_platform_wording_release_away");
        try {
            wording.reload();
            MvcResult answer = mvc.perform(get("/api/v1/wording")).andReturn();
            assertThat(answer.getResponse().getStatus()).isEqualTo(503);
            assertThat(answer.getResponse().getHeader("ETag")).isNull();
        } finally {
            db.execute("ALTER TABLE app_lm_platform_wording_release_away RENAME TO app_lm_platform_wording_release");
        }
    }

    private JsonNode bundle() throws Exception {
        return body(mvc.perform(get("/api/v1/wording")).andReturn());
    }

    private static String draftOf(String key) {
        return WORDING + "/drafts/" + key;
    }

    private static JsonNode entryOf(JsonNode list, String key) {
        List<String> keys = new ArrayList<>();
        for (JsonNode entry : list.get("entries")) {
            if (entry.get("key").asString().equals(key)) {
                return entry;
            }
            keys.add(entry.get("key").asString());
        }
        throw new AssertionError("No " + key + " among " + keys);
    }
}
