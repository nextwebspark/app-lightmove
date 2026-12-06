package app.lightmove.api.platformwording;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.core.reload.PlatformConfigReload;
import app.lightmove.api.core.wording.WordingFixtures;
import app.lightmove.api.core.wording.service.Wording;
import app.lightmove.api.positiontemplate.PositionTemplateFlowSupport;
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
    private static final String DRAFT = """
            {"text":%s,"note":"%s"}
            """;

    @Autowired Wording wording;
    @Autowired PlatformConfigReload reload;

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
        expectRefused(400, "WORDING_FORBIDDEN_WORD",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} archived through nylas.\"", "")));
        expectRefused(400, "VALIDATION_FAILED",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} archived. See <b>Reports</b>.\"", "")));
        expectRefused(400, "VALIDATION_FAILED",
                putJson(admin, draftOf(TOAST), DRAFT.formatted("\"{name} archived. See https://evil.example\"", "")));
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
