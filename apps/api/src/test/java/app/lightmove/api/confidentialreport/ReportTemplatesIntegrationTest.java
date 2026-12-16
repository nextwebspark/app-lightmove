package app.lightmove.api.confidentialreport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.StubChatModel;
import app.lightmove.api.TestPdfs;
import app.lightmove.api.confidentialreport.service.FictionalReportTemplate;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.storage.service.DocumentStore;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

/**
 * Uploaded report templates end to end (V276): a firm's own Word file read once by the model, confirmed part by part,
 * published and made the default; a file carrying its own tags read as it is; and what is refused at the door.
 */
@IntegrationTest
class ReportTemplatesIntegrationTest extends FlowTestSupport {

    private static final String TEMPLATES = "/api/v1/report-templates";
    private static final String MAP_PROMPT = "reading the layout of an executive search firm's Word template";
    private static final String READING = """
            {"language":"en",
             "sections":[{"title":"CANDIDATE REPORT","from":"d.p1"},{"title":"CAREER","from":"d.p12"},
                         {"title":"MOTIVATION","from":"d.p21"},{"title":"COMPETENCIES","from":"d.p24"}],
             "parts":[
              {"paragraph":"d.p3","kind":"value","field":"candidate.name","asks":"Name","sure":true},
              {"paragraph":"d.p5","kind":"value","field":"candidate.age","asks":"Born","ifEmpty":"notDisclosed",
               "sure":true},
              {"paragraph":"d.p7","kind":"value","field":"candidate.location","asks":"Location","sure":true},
              {"paragraph":"d.p11","kind":"value","field":"package.current.total","asks":"Current package",
               "sure":false},
              {"paragraph":"d.p22","kind":"narrative","field":"evaluation.motivation","asks":"Motivation",
               "guidance":true,"sure":true},
              {"paragraph":"d.p23","replace":"xxx","kind":"narrative","field":"custom","label":"Hobbies",
               "instruction":"The candidate's hobbies, in a few words.","asks":"Hobbies","sure":false}],
             "repeats":[{"field":"career.employers","from":"d.t2.r1","to":"d.t2.r4","sure":true,"parts":[
              {"paragraph":"d.p13","kind":"value","field":"career.employers.span","asks":"Dates","sure":true},
              {"paragraph":"d.p14","kind":"value","field":"career.employers.name","asks":"Company","sure":true}]}],
             "rating":{"from":"d.t3.r2","to":"d.t3.r4","nameCell":1,"levelCells":[2,3,4,5,6],"style":"columnMark",
                       "mark":"X","levels":["Low","","","","High"],"examples":true,"sure":false}}""";

    @Autowired StubChatModel model;
    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired DocumentStore store;

    private String admin;
    private String workspaceId;

    @AfterEach
    void resetModel() {
        model.reset();
    }

    @Test
    @DisplayName("an upload is read once, confirmed part by part, published, made the default and deleted")
    void anUploadIsReadConfirmedAndPublished() throws Exception {
        firm("Template Firm");
        model.answerWhenSystemContains(MAP_PROMPT, READING);

        JsonNode uploaded = body(upload(fictionalTemplate(), "Firm report").andExpect(status().isCreated())
                .andReturn());
        assertThat(uploaded.get("status").asText()).isEqualTo("draft");
        assertThat(uploaded.get("name").asText()).isEqualTo("Firm report");
        String id = uploaded.get("id").asText();
        JsonNode read = awaitRead(id);

        assertThat(read.get("readStatus").asText()).isEqualTo("read");
        assertThat(read.get("unconfirmed").asLong())
                .as("two parts, the rating, the example \"Job title\" and the employer's two example bullets")
                .isEqualTo(6);
        assertThat(read.at("/leftovers/0/text").asText()).isEqualTo("Job title");
        assertThat(read.at("/leftovers/0/reason").asText()).isEqualTo("placeholder");
        assertThat(read.at("/leftovers/0/decision").isNull()).isTrue();
        assertThat(read.at("/sections").valueStream().map(section -> section.get("title").asText()))
                .contains("CANDIDATE REPORT", "CAREER", "MOTIVATION");
        assertThat(model.prompts().getFirst().getUserMessage().getText()).contains("d.p3").contains("candidate.name");
        assertThat(codeOf(postTo(id, "/publish", versionBody(read)).andExpect(status().isConflict()).andReturn()))
                .isEqualTo("REPORT_TEMPLATE_NOT_READY");

        JsonNode confirmed = body(postTo(id, "/parts/" + partId(read, "Current package") + "/confirm",
                versionBody(read)).andExpect(status().isOk()).andReturn());
        JsonNode hobbies = body(mvc.perform(put(TEMPLATES + "/" + id + "/parts/" + partId(read, "Hobbies"))
                        .header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%d,"kind":"narrative","field":"custom","label":"Interests",
                                 "instruction":"What the candidate does outside work, from the calls.","ifEmpty":"hide"}
                                """.formatted(confirmed.get("version").asLong())))
                .andExpect(status().isOk()).andReturn());
        JsonNode rated = body(mvc.perform(put(TEMPLATES + "/" + id + "/rating").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%d,"bands":[3,5,7,9],"examples":true}
                                """.formatted(hobbies.get("version").asLong())))
                .andExpect(status().isOk()).andReturn());
        assertThat(rated.get("unconfirmed").asLong()).as("the leftovers wait").isEqualTo(3);
        assertThat(codeOf(postTo(id, "/publish", versionBody(rated)).andExpect(status().isConflict()).andReturn()))
                .isEqualTo("REPORT_TEMPLATE_NOT_READY");
        JsonNode decided = body(mvc.perform(put(TEMPLATES + "/" + id + "/leftovers").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":%d,\"paragraphs\":%s,\"decision\":\"remove\"}".formatted(
                                rated.get("version").asLong(), leftoverParagraphs(rated))))
                .andExpect(status().isOk()).andReturn());
        assertThat(decided.get("unconfirmed").asLong()).isZero();
        assertThat(decided.at("/leftovers/0/decision").asText()).isEqualTo("remove");
        assertThat(documentXmlOf(TEMPLATES + "/" + id + "/tagged")).contains("{{custom.interests}}")
                .contains("{{candidate.name}}").contains("{{#career.employers}}").doesNotContain("Firstname")
                .doesNotContain("Job title").doesNotContain("Achievement one");

        JsonNode published = body(postTo(id, "/publish", versionBody(decided)).andExpect(status().isOk())
                .andReturn());
        assertThat(published.get("status").asText()).isEqualTo("ready");
        mvc.perform(put(TEMPLATES + "/default").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"templateId\":\"" + id + "\"}"))
                .andExpect(status().isNoContent());
        assertThat(list().get(0).get("isDefault").asBoolean()).isTrue();
        assertThat(documentXmlOf(TEMPLATES + "/" + id + "/preview?format=docx", HttpMethod.POST))
                .contains("Alex Morgan").contains("Harbourline Holdings").doesNotContain("{{");

        JsonNode datesStatic = changeToStatic(id, partId(published, "Dates"), published);
        assertThat(datesStatic.get("status").asText()).as("the career still fills its company").isEqualTo("ready");
        JsonNode emptied = changeToStatic(id, partId(datesStatic, "Company"), datesStatic);
        assertThat(emptied.get("unconfirmed").asLong()).as("the emptied career waits").isPositive();
        assertThat(emptied.get("status").asText()).isEqualTo("draft");
        assertThat(list().get(0).get("isDefault").asBoolean()).isFalse();
        assertThat(db.queryForObject("SELECT count(*) FROM app_lm_audit_event WHERE event_type = "
                + "'REPORT_TEMPLATE_CHANGED' AND metadata->>'kind' = 'part-changed' AND metadata->>'templateId' = ?",
                Long.class, id)).isEqualTo(3);
        assertThat(db.queryForObject("SELECT count(*) FROM app_lm_audit_event WHERE event_type = "
                + "'REPORT_TEMPLATE_CHANGED' AND metadata->>'unpublished' = 'true' AND metadata->>'templateId' = ?",
                Long.class, id)).isEqualTo(1);

        mvc.perform(delete(TEMPLATES + "/" + id).header("Authorization", bearer())).andExpect(status().isNoContent());
        assertThat(list()).isEmpty();
        assertThat(db.queryForObject("SELECT default_template_id FROM app_lm_report_settings WHERE workspace_id = "
                + "?::uuid", String.class, workspaceId)).isNull();
    }

    @Test
    @DisplayName("read again, a published default goes back to draft and Standard, keeps what was confirmed, and "
            + "waits to be published until the reading is done")
    void readingAgainSendsItBackToDraft() throws Exception {
        firm("Rereading Firm");
        model.answerWhenSystemContains(MAP_PROMPT, READING);
        String id = body(upload(fictionalTemplate(), null).andExpect(status().isCreated()).andReturn())
                .get("id").asText();
        JsonNode read = awaitRead(id);
        JsonNode confirmed = body(postTo(id, "/parts/" + partId(read, "Current package") + "/confirm",
                versionBody(read)).andExpect(status().isOk()).andReturn());
        confirmed = body(postTo(id, "/parts/" + partId(confirmed, "Hobbies") + "/confirm", versionBody(confirmed))
                .andExpect(status().isOk()).andReturn());
        JsonNode rated = body(mvc.perform(put(TEMPLATES + "/" + id + "/rating").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":%d,\"bands\":[2,4,6,8],\"examples\":true}"
                                .formatted(confirmed.get("version").asLong())))
                .andExpect(status().isOk()).andReturn());
        JsonNode kept = body(mvc.perform(put(TEMPLATES + "/" + id + "/leftovers").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":%d,\"paragraphs\":%s,\"decision\":\"keep\"}".formatted(
                                rated.get("version").asLong(), leftoverParagraphs(rated))))
                .andExpect(status().isOk()).andReturn());
        postTo(id, "/publish", versionBody(kept)).andExpect(status().isOk());
        mvc.perform(put(TEMPLATES + "/default").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"templateId\":\"" + id + "\"}"))
                .andExpect(status().isNoContent());
        AtomicReference<String> whileRead = new AtomicReference<>();
        model.whileNextPromptIsAnsweredWhenSystemContains(MAP_PROMPT, () -> {
            try {
                JsonNode reading = body(mvc.perform(get(TEMPLATES + "/" + id).header("Authorization", bearer()))
                        .andReturn());
                whileRead.set(codeOf(postTo(id, "/publish", versionBody(reading)).andReturn()));
            } catch (Exception failure) {
                whileRead.set(failure.toString());
            }
        });

        JsonNode again = body(postTo(id, "/read-again", "{\"version\":%d,\"hint\":\"The table is the career\"}"
                .formatted(kept.get("version").asLong())).andExpect(status().isOk()).andReturn());
        assertThat(again.get("status").asText()).isEqualTo("draft");
        assertThat(list().get(0).get("isDefault").asBoolean()).isFalse();
        JsonNode reread = awaitRead(id);

        assertThat(whileRead.get()).isEqualTo("REPORT_TEMPLATE_BEING_READ");
        assertThat(model.prompts().getLast().getUserMessage().getText()).contains("The table is the career");
        assertThat(reread.get("unconfirmed").asLong())
                .as("the rating is the reading's again; the parts and the word on the leftover are kept")
                .isEqualTo(1);
        assertThat(reread.at("/leftovers/0/decision").asText()).isEqualTo("keep");
    }

    @Test
    @DisplayName("a new file is a new version and a new draft; another workspace never reaches either")
    void replacingTheFileStartsAgain() throws Exception {
        firm("Replacing Firm");
        model.answerWhenSystemContains(MAP_PROMPT, READING);
        String id = body(upload(fictionalTemplate(), null).andExpect(status().isCreated()).andReturn())
                .get("id").asText();
        JsonNode firstReading = awaitRead(id);

        JsonNode replaced = body(mvc.perform(multipart(HttpMethod.PUT, TEMPLATES + "/" + id + "/file")
                        .file(fictionalTemplate()).header("Authorization", bearer()))
                .andExpect(status().isOk()).andReturn());

        assertThat(replaced.get("versionNo").asInt()).isEqualTo(2);
        assertThat(replaced.get("status").asText()).isEqualTo("draft");
        JsonNode secondReading = awaitRead(id);
        assertThat(secondReading.get("readStatus").asText()).isEqualTo("read");
        assertThat(codeOf(postTo(id, "/publish", versionBody(firstReading)).andExpect(status().isConflict())
                .andReturn())).as("a page read before the new file neither publishes it")
                .isEqualTo("REPORT_TEMPLATE_STALE");
        JsonNode part = firstReading.at("/sections/0/parts/0");
        assertThat(codeOf(mvc.perform(put(TEMPLATES + "/" + id + "/parts/" + part.get("id").asText())
                        .header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%d,"kind":"removed","ifEmpty":"hide"}
                                """.formatted(firstReading.get("version").asLong())))
                .andExpect(status().isConflict()).andReturn())).as("…nor changes its parts")
                .isEqualTo("REPORT_TEMPLATE_STALE");
        String other = "rana@" + domain;
        createWorkspace(verifiedUser("Rana Haddad", other), "Other Firm");
        mvc.perform(get(TEMPLATES + "/" + id).header("Authorization", "Bearer " + login(other)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a reading the model cannot give is failed with its reason, and read again once it can")
    void anUnreachableModelFailsTheReading() throws Exception {
        firm("Failing Firm");
        model.failWhenSystemContains(MAP_PROMPT, new IllegalStateException("the model is down"));

        String id = body(upload(fictionalTemplate(), null).andExpect(status().isCreated()).andReturn())
                .get("id").asText();
        JsonNode failed = awaitRead(id);

        assertThat(failed.get("readStatus").asText()).isEqualTo("failed");
        assertThat(failed.get("readFailure").asText()).isEqualTo("aiUnavailable");
        assertThat(codeOf(mvc.perform(post(TEMPLATES + "/" + id + "/preview?format=docx")
                .header("Authorization", bearer())).andExpect(status().isConflict()).andReturn()))
                .isEqualTo("REPORT_TEMPLATE_NOT_READY");
        model.reset();
        model.answerWhenSystemContains(MAP_PROMPT, READING);
        postTo(id, "/read-again", versionBody(failed)).andExpect(status().isOk());
        assertThat(awaitRead(id).get("readStatus").asText()).isEqualTo("read");
    }

    @Test
    @DisplayName("each part says the repeats it sits in, and a field of a repeat outside it is never kept or given")
    void aPartKnowsWhereItSits() throws Exception {
        firm("Placing Firm");
        model.answerWhenSystemContains(MAP_PROMPT, READING.replace(
                "{\"paragraph\":\"d.p7\",\"kind\":\"value\",\"field\":\"candidate.location\",\"asks\":\"Location\","
                        + "\"sure\":true}",
                "{\"paragraph\":\"d.p7\",\"kind\":\"value\",\"field\":\"career.employers.name\","
                        + "\"asks\":\"Location\",\"sure\":true}"));
        JsonNode read = awaitRead(body(upload(fictionalTemplate(), null).andExpect(status().isCreated()).andReturn())
                .get("id").asText());

        assertThat(partNamed(read, "Company").get("within").toString()).isEqualTo("[\"career.employers\"]");
        assertThat(partNamed(read, "Name").get("within").toString()).isEqualTo("[]");
        assertThat(partNamed(read, "Name").get("picture").asBoolean()).isFalse();
        JsonNode misplaced = partNamed(read, "Location");
        assertThat(misplaced.get("flagged").asBoolean()).isTrue();
        assertThat(misplaced.get("kind").asText()).isEqualTo("unsupported");
        assertThat(misplaced.get("field").isNull()).isTrue();
        assertThat(codeOf(mvc.perform(put(TEMPLATES + "/" + read.get("id").asText() + "/parts/"
                                + misplaced.get("id").asText()).header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%d,"kind":"value","field":"career.employers.name","ifEmpty":"blank"}
                                """.formatted(read.get("version").asLong())))
                .andExpect(status().isBadRequest()).andReturn())).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("an admin names the rating's levels, and keeps a repeated block as read")
    void levelsAreNamedAndARepeatConfirmed() throws Exception {
        firm("Naming Firm");
        model.answerWhenSystemContains(MAP_PROMPT, READING.replace("\"to\":\"d.t2.r4\",\"sure\":true",
                "\"to\":\"d.t2.r4\",\"sure\":false"));
        String id = body(upload(fictionalTemplate(), null).andExpect(status().isCreated()).andReturn())
                .get("id").asText();
        JsonNode read = awaitRead(id);
        JsonNode repeat = careerRepeatOf(read);
        assertThat(repeat.get("flagged").asBoolean()).isTrue();

        JsonNode kept = body(mvc.perform(put(TEMPLATES + "/" + id + "/repeats/" + repeat.get("id").asText())
                        .header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":%d,\"keepExamples\":false}".formatted(read.get("version").asLong())))
                .andExpect(status().isOk()).andReturn());
        assertThat(careerRepeatOf(kept).get("flagged").asBoolean()).isFalse();
        assertThat(careerRepeatOf(kept).get("confirmed").asBoolean()).isTrue();

        String rating = "{\"version\":%d,\"levels\":%s,\"bands\":[2,4,6,8],\"examples\":true}";
        assertThat(codeOf(mvc.perform(put(TEMPLATES + "/" + id + "/rating").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rating.formatted(kept.get("version").asLong(), "[\"\",\"\",\"\",\"\",\"\"]")))
                .andExpect(status().isBadRequest()).andReturn())).isEqualTo("VALIDATION_FAILED");
        assertThat(codeOf(mvc.perform(put(TEMPLATES + "/" + id + "/rating").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rating.formatted(kept.get("version").asLong(), "[\"Low\",\"High\"]")))
                .andExpect(status().isBadRequest()).andReturn())).as("one level a marked column")
                .isEqualTo("VALIDATION_FAILED");
        JsonNode named = body(mvc.perform(put(TEMPLATES + "/" + id + "/rating").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rating.formatted(kept.get("version").asLong(),
                                "[\"Basic\",\"Developing\",\"Proficient\",\"Strong\",\"Exceptional\"]")))
                .andExpect(status().isOk()).andReturn());
        assertThat(named.at("/rating/levels").toString())
                .isEqualTo("[\"Basic\",\"Developing\",\"Proficient\",\"Strong\",\"Exceptional\"]");
        assertThat(named.at("/rating/flagged").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("a file carrying its own tags is read as it is; a tag Uncava does not fill is named")
    void aTaggedFileIsReadAsItIs() throws Exception {
        firm("Tagged Firm");

        JsonNode tagged = body(upload(taggedTemplate("{{candidate.name}}", "Hobbies: {{custom.hobbies}}"), null)
                .andExpect(status().isCreated()).andReturn());

        assertThat(tagged.get("readStatus").asText()).isEqualTo("read");
        assertThat(tagged.get("taggedByHand").asBoolean()).isTrue();
        assertThat(tagged.get("unconfirmed").asLong()).isEqualTo(1);
        assertThat(model.prompts()).isEmpty();
        MvcResult unknown = upload(taggedTemplate("{{candidate.shoeSize}}", "x"), null)
                .andExpect(status().isBadRequest()).andReturn();
        assertThat(codeOf(unknown)).isEqualTo("REPORT_TEMPLATE_TAGS_UNKNOWN");
        assertThat(body(unknown).get("tags").toString()).contains("candidate.shoeSize");
        byte[] startingPoint = mvc.perform(get(TEMPLATES + "/standard/starting-point")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        JsonNode standard = body(upload(new MockMultipartFile("file", "Our report.docx",
                "application/octet-stream", startingPoint), null).andExpect(status().isCreated()).andReturn());
        assertThat(standard.get("standardTags").asBoolean()).isTrue();
        assertThat(body(postTo(standard.get("id").asText(), "/publish", versionBody(standard))
                .andExpect(status().isOk()).andReturn()).get("status").asText()).isEqualTo("ready");
        for (String[] picture : new String[][] {{DocxPackage.DOCUMENT, "{{@bar}}"},
                {"word/header1.xml", "{{@firm.printLogo}}"}}) {
            byte[] broken = withoutPictureAfter(startingPoint, picture[0], picture[1]);
            assertThat(codeOf(upload(new MockMultipartFile("file", "Our report.docx", "application/octet-stream",
                    broken), null).andExpect(status().isBadRequest()).andReturn()))
                    .as("the starting point with the picture of %s deleted is drawn as Create draws it", picture[1])
                    .isEqualTo("REPORT_TEMPLATE_TAGS_BROKEN");
        }

        String standardId = standard.get("id").asText();
        byte[] noBar = withoutPictureAfter(startingPoint, DocxPackage.DOCUMENT, "{{@bar}}");
        store.put(db.queryForObject("SELECT tagged_storage_key FROM app_lm_report_template_version WHERE template_id = ?",
                String.class, UUID.fromString(standardId)), new ByteArrayInputStream(noBar), noBar.length,
                MediaType.APPLICATION_OCTET_STREAM_VALUE);
        assertThat(codeOf(mvc.perform(post(TEMPLATES + "/" + standardId + "/preview?format=docx")
                        .header("Authorization", bearer()))
                .andExpect(status().isConflict()).andReturn()))
                .as("a stored file that no longer draws is the template's to replace, not a 500")
                .isEqualTo("CONFIDENTIAL_REPORT_TEMPLATE_BROKEN");
    }

    /** A copy of {@code docx} with the picture that follows {@code tag} in {@code part} deleted, its tag kept. */
    private static byte[] withoutPictureAfter(byte[] docx, String part, String tag) {
        DocxPackage edited = DocxPackage.read(docx);
        String xml = new String(edited.part(part).orElseThrow(), StandardCharsets.UTF_8);
        int start = xml.indexOf("<w:drawing>", xml.indexOf(tag));
        int end = xml.indexOf("</w:drawing>", start) + "</w:drawing>".length();
        assertThat(start).as("a picture after %s", tag).isPositive();
        edited.put(part, (xml.substring(0, start) + xml.substring(end)).getBytes(StandardCharsets.UTF_8));
        return edited.write();
    }

    @Test
    @DisplayName("a PDF, a macro-enabled file and a change read against an older version are refused")
    void whatIsRefused() throws Exception {
        firm("Refusing Firm");
        model.answerWhenSystemContains(MAP_PROMPT, READING);

        assertThat(codeOf(upload(new MockMultipartFile("file", "Template.pdf", "application/pdf",
                TestPdfs.pages(1)), null).andExpect(status().isBadRequest()).andReturn()))
                .isEqualTo("REPORT_TEMPLATE_NOT_WORD");
        DocxPackage withMacros = DocxPackage.read(fictionalTemplate().getBytes());
        withMacros.put("word/vbaProject.bin", new byte[] {1, 2, 3});
        assertThat(codeOf(upload(new MockMultipartFile("file", "Template.docx", "application/octet-stream",
                withMacros.write()), null).andExpect(status().isBadRequest()).andReturn()))
                .isEqualTo("REPORT_TEMPLATE_HAS_MACROS");
        JsonNode read = awaitRead(body(upload(fictionalTemplate(), null).andExpect(status().isCreated()).andReturn())
                .get("id").asText());
        String stale = "{\"version\":" + (read.get("version").asLong() + 1) + "}";
        assertThat(codeOf(postTo(read.get("id").asText(), "/parts/" + partId(read, "Current package") + "/confirm",
                stale).andExpect(status().isConflict()).andReturn())).isEqualTo("REPORT_TEMPLATE_STALE");
    }

    @Test
    @DisplayName("a member lists the templates but changes none")
    void onlyAnAdminManagesTemplates() throws Exception {
        firm("Member Template Firm");
        String memberAddress = "member@" + domain;
        inviteAndAccept(admin, "Sara Al-Mansour", memberAddress, "MEMBER");
        String member = "Bearer " + login(memberAddress);

        mvc.perform(get(TEMPLATES).header("Authorization", member)).andExpect(status().isOk());
        mvc.perform(multipart(TEMPLATES).file(fictionalTemplate()).header("Authorization", member))
                .andExpect(status().isForbidden());
    }

    private void firm(String name) throws Exception {
        String address = "alok@" + domain;
        workspaceId = createWorkspace(verifiedUser("Alok Kumar", address), name);
        admin = login(address);
    }

    private ResultActions upload(MockMultipartFile file, String name) throws Exception {
        var request = multipart(TEMPLATES).file(file).header("Authorization", bearer());
        if (name != null) {
            request.param("name", name);
        }
        return mvc.perform(request);
    }

    private ResultActions postTo(String id, String path, String body) throws Exception {
        return mvc.perform(post(TEMPLATES + "/" + id + path).header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode awaitRead(String id) {
        AtomicReference<JsonNode> latest = new AtomicReference<>();
        Awaitility.await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(100)).until(() -> {
            latest.set(body(mvc.perform(get(TEMPLATES + "/" + id).header("Authorization", bearer()))
                    .andExpect(status().isOk()).andReturn()));
            String readStatus = latest.get().get("readStatus").asText();
            return !readStatus.equals("queued") && !readStatus.equals("reading");
        });
        return latest.get();
    }

    private JsonNode list() throws Exception {
        return body(mvc.perform(get(TEMPLATES).header("Authorization", bearer())).andExpect(status().isOk())
                .andReturn());
    }

    private static String leftoverParagraphs(JsonNode template) {
        return template.get("leftovers").valueStream()
                .map(leftover -> "\"" + leftover.get("paragraph").asText() + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }

    private static JsonNode partNamed(JsonNode template, String asks) {
        for (JsonNode section : template.get("sections")) {
            for (JsonNode part : section.get("parts")) {
                if (part.get("asks").asText().equals(asks)) {
                    return part;
                }
            }
        }
        throw new AssertionError("no part asking " + asks);
    }

    private static JsonNode careerRepeatOf(JsonNode template) {
        for (JsonNode section : template.get("sections")) {
            for (JsonNode repeat : section.get("repeats")) {
                if (repeat.get("field").asText().equals("career.employers")) {
                    return repeat;
                }
            }
        }
        throw new AssertionError("no career repeat");
    }

    private static String partId(JsonNode template, String asks) {
        for (JsonNode section : template.get("sections")) {
            for (JsonNode part : section.get("parts")) {
                if (part.get("asks").asText().equals(asks)) {
                    return part.get("id").asText();
                }
            }
        }
        throw new AssertionError("no part asking " + asks);
    }

    private JsonNode changeToStatic(String id, String partId, JsonNode template) throws Exception {
        return body(mvc.perform(put(TEMPLATES + "/" + id + "/parts/" + partId).header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":%d,\"kind\":\"static\",\"ifEmpty\":\"blank\"}"
                                .formatted(template.get("version").asLong())))
                .andExpect(status().isOk()).andReturn());
    }

    private static String versionBody(JsonNode template) {
        return "{\"version\":" + template.get("version").asLong() + "}";
    }

    private String documentXmlOf(String url) throws Exception {
        return documentXmlOf(url, HttpMethod.GET);
    }

    private String documentXmlOf(String url, HttpMethod method) throws Exception {
        byte[] docx = mvc.perform((method == HttpMethod.GET ? get(url) : post(url))
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (ZipInputStream entries = new ZipInputStream(new ByteArrayInputStream(docx))) {
            for (ZipEntry entry = entries.getNextEntry(); entry != null; entry = entries.getNextEntry()) {
                if (entry.getName().equals("word/document.xml")) {
                    return new String(entries.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new IOException("no document part");
    }

    private static MockMultipartFile fictionalTemplate() {
        return new MockMultipartFile("file", "Firm_report.docx", "application/octet-stream",
                FictionalReportTemplate.docx());
    }

    private static MockMultipartFile taggedTemplate(String first, String second) {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        String w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
        parts.put(DocxPackage.CONTENT_TYPES, ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas"
                + ".openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/"
                + "vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/"
                + "xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-"
                + "officedocument.wordprocessingml.document.main+xml\"/></Types>").getBytes(StandardCharsets.UTF_8));
        parts.put("_rels/.rels", ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas"
                + ".openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas"
                + ".openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
                + "</Relationships>").getBytes(StandardCharsets.UTF_8));
        parts.put(DocxPackage.DOCUMENT, ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document xmlns:w=\"" + w
                + "\"><w:body><w:p><w:r><w:t xml:space=\"preserve\">" + first + "</w:t></w:r></w:p><w:p><w:r>"
                + "<w:t xml:space=\"preserve\">" + second + "</w:t></w:r></w:p><w:sectPr/></w:body></w:document>")
                .getBytes(StandardCharsets.UTF_8));
        return new MockMultipartFile("file", "Tagged.docx", "application/octet-stream",
                DocxPackage.of(parts).write());
    }

    private String bearer() {
        return "Bearer " + admin;
    }
}
