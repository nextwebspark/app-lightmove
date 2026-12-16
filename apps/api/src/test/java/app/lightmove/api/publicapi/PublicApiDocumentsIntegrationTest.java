package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.mcp.McpFlowSupport;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * Documents over the public API and MCP: filed once per Idempotency-Key under the drawer's own rules, listed, and
 * downloaded as an attachment with its audit line; never readable by a key without documents:read, and never
 * handed to a model.
 */
@IntegrationTest
class PublicApiDocumentsIntegrationTest extends McpFlowSupport {

    @Autowired @FixtureJdbc JdbcTemplate db;

    @Test
    @DisplayName("a CV is filed once per key, listed, and downloaded as an audited attachment")
    void filesListsAndDownloads() throws Exception {
        Firm firm = firm();
        String key = keyOf(firm.admin, "documents:write");
        String url = "/api/v1/public/projects/" + firm.projectId + "/candidates/" + firm.candidateId + "/documents";

        MvcResult filed = upload(key, url, "doc-1", pdf("Layla Haddad CV.pdf"), 201);
        JsonNode document = body(filed).get("document");
        assertThat(body(filed).get("outcome").asText()).isEqualTo("created");
        assertThat(document.get("category").asText()).as("guessed from the name").isEqualTo("cv");
        assertThat(filed.getResponse().getHeader("Idempotent-Replayed")).isEqualTo("false");
        MvcResult replayed = upload(key, url, "doc-1", pdf("Layla Haddad CV.pdf"), 201);
        assertThat(replayed.getResponse().getHeader("Idempotent-Replayed")).isEqualTo("true");

        JsonNode listed = body(mvc.perform(get(url).header("Authorization", "Bearer " + key))
                .andExpect(status().isOk()).andReturn());
        assertThat(listed.get("documents")).as("one document, however often it was retried").hasSize(1);
        String versionId = listed.at("/documents/0/versions/0/id").asText();

        MvcResult downloaded = mvc.perform(get(url + "/" + document.get("id").asText() + "/versions/" + versionId
                        + "/content").header("Authorization", "Bearer " + key))
                .andExpect(status().isOk()).andReturn();
        assertThat(downloaded.getResponse().getContentAsString()).startsWith("%PDF-");
        assertThat(downloaded.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment");
        assertThat(downloaded.getResponse().getContentType()).isEqualTo(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        assertThat(db.queryForObject("""
                select count(*) from app_lm_audit_event
                where event_type = 'PERSON_DOCUMENT_DOWNLOADED' and metadata->>'versionId' = ?""",
                Integer.class, versionId)).isEqualTo(1);
    }

    @Test
    @DisplayName("documents need their own scope, the drawer's type rule holds, and a model sees names, never contents")
    void scopesRulesAndMcp() throws Exception {
        Firm firm = firm();
        String url = "/api/v1/public/projects/" + firm.projectId + "/candidates/" + firm.candidateId + "/documents";
        String candidates = keyOf(firm.admin, "candidates:write");
        assertThat(body(mvc.perform(get(url).header("Authorization", "Bearer " + candidates))
                .andExpect(status().isForbidden()).andReturn()).get("requiredScope").asText())
                .as("a CV is personal data: candidates:write never reads it").isEqualTo("documents:read");

        String key = keyOf(firm.admin, "documents:write", "mcp:use");
        upload(key, url, null, new MockMultipartFile("file", "cv.pdf", "application/pdf",
                "not a pdf at all".getBytes(StandardCharsets.US_ASCII)), 400);
        upload(key, url, null, pdf("Layla Haddad CV.pdf"), 201);

        JsonNode listed = resultOf(tool(key, "uncava_list_documents", """
                {"positionId":"%s","candidateId":"%s"}""".formatted(firm.projectId, firm.candidateId)));
        assertThat(listed.at("/documents/0/versions/0/fileName").asText()).isEqualTo("Layla Haddad CV.pdf");
        assertThat(listed.toString()).doesNotContain("%PDF");
    }

    private MvcResult upload(String key, String url, String idempotencyKey, MockMultipartFile file, int expected)
            throws Exception {
        var request = multipart(url).file(file).header("Authorization", "Bearer " + key);
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        MvcResult answered = mvc.perform(request).andReturn();
        assertThat(answered.getResponse().getStatus()).as(answered.getResponse().getContentAsString())
                .isEqualTo(expected);
        return answered;
    }

    private static MockMultipartFile pdf(String fileName) {
        return new MockMultipartFile("file", fileName, "application/pdf",
                "%PDF-1.7\nLayla Haddad, CFO".getBytes(StandardCharsets.US_ASCII));
    }

    private record Firm(String admin, String projectId, String candidateId) {}

    private Firm firm() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String companyId = capture(admin, projectId, "ACWA Power");
        String candidateId = body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"triageCompanyId\":\"" + companyId + "\",\"fullName\":\"Layla Haddad\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"publicApi\":true,\"mcp\":true}"))
                .andExpect(status().isOk());
        return new Firm(admin, projectId, candidateId);
    }
}
