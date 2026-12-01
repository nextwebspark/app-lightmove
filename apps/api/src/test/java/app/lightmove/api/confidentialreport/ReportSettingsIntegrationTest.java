package app.lightmove.api.confidentialreport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.RecordingPdfConverter;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import app.lightmove.api.core.storage.service.DocumentStore;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * Standard's branding (V271): read by any staff member, changed by an admin alone, its print logo kept in the bucket
 * and its old file deleted when replaced, and previewed on a fictional candidate as Word or PDF.
 */
@IntegrationTest
class ReportSettingsIntegrationTest extends FlowTestSupport {

    private static final String SETTINGS = "/api/v1/report-settings";

    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired DocumentStore store;
    @Autowired RecordingPdfConverter converter;

    private String admin;
    private String workspaceId;

    @AfterEach
    void restoreConverter() {
        converter.reset();
    }

    @Test
    @DisplayName("an admin reads the defaults, saves an accent and the credit line, and the change is audited")
    void anAdminBrandsStandard() throws Exception {
        firm("Branding Firm");

        JsonNode defaults = read(admin);
        assertThat(defaults.get("accentColour").asText()).isEqualTo("#1F2A37");
        assertThat(defaults.get("defaultAccentColour").asText()).isEqualTo("#1F2A37");
        assertThat(defaults.get("showCreditLine").asBoolean()).isTrue();
        assertThat(defaults.get("printLogo").isNull()).isTrue();
        assertThat(defaults.get("workspaceLogo").asBoolean()).isFalse();
        assertThat(defaults.get("pdfPreview").asBoolean()).isTrue();
        assertThat(defaults.get("defaultAttachments").toString()).isEqualTo("[\"cv\"]");
        assertThat(defaults.get("updatedAt").isNull()).isTrue();

        JsonNode saved = body(mvc.perform(put(SETTINGS).header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accentColour":"0f5c63","showCreditLine":false}"""))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(saved.get("accentColour").asText()).isEqualTo("#0F5C63");
        assertThat(saved.get("showCreditLine").asBoolean()).isFalse();
        assertThat(saved.get("updatedAt").isNull()).isFalse();
        assertThat(saved.get("defaultAttachments").toString()).isEqualTo("[\"cv\"]");
        assertThat(read(admin).get("accentColour").asText()).isEqualTo("#0F5C63");
        assertThat(db.queryForObject("""
                SELECT metadata ->> 'kind' FROM app_lm_audit_event
                WHERE event_type = 'REPORT_BRANDING_UPDATED' AND workspace_id = ?::uuid""", String.class, workspaceId))
                .isEqualTo("colours");
    }

    @Test
    @DisplayName("the categories a new draft attaches are saved in their own order, and never another report")
    void theDefaultAttachmentsAreSaved() throws Exception {
        firm("Attachments Firm");

        JsonNode saved = body(mvc.perform(put(SETTINGS).header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accentColour":"#1F2A37","showCreditLine":true,
                                 "defaultAttachments":["reference","cv","reference"]}"""))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(saved.get("defaultAttachments").toString()).isEqualTo("[\"cv\",\"reference\"]");
        assertThat(db.queryForObject("SELECT default_attachments::text FROM app_lm_report_settings"
                + " WHERE workspace_id = ?::uuid", String.class, workspaceId)).isEqualTo("[\"CV\", \"REFERENCE\"]");
        MvcResult another = mvc.perform(put(SETTINGS).header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accentColour":"#1F2A37","showCreditLine":true,
                                 "defaultAttachments":["confidential_report"]}"""))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(body(another).toString()).contains("defaultAttachments");
        mvc.perform(put(SETTINGS).header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accentColour":"#0F5C63","showCreditLine":true}"""))
                .andExpect(status().isOk());
        assertThat(read(admin).get("defaultAttachments").toString()).isEqualTo("[\"cv\",\"reference\"]");
    }

    @Test
    @DisplayName("an accent that is not six hex digits is refused with the field named")
    void aMalformedAccentIsRefused() throws Exception {
        firm("Malformed Accent Firm");

        MvcResult refused = mvc.perform(put(SETTINGS).header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accentColour":"teal","showCreditLine":true}"""))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertThat(codeOf(refused)).isEqualTo("VALIDATION_FAILED");
        assertThat(body(refused).toString()).contains("accentColour");
    }

    @Test
    @DisplayName("a member reads the branding but changes none of it, and a client seat reaches none of it")
    void onlyAnAdminChangesTheBranding() throws Exception {
        firm("Member Branding Firm");
        String memberAddress = "member@" + domain;
        inviteAndAccept(admin, "Sara Al-Mansour", memberAddress, "MEMBER");
        String member = login(memberAddress);
        String client = clientRepresentative(admin, "Omar Client", "omar@client-" + domain);

        mvc.perform(get(SETTINGS).header("Authorization", "Bearer " + member)).andExpect(status().isOk());
        mvc.perform(put(SETTINGS).header("Authorization", "Bearer " + member)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accentColour":"#0F5C63","showCreditLine":true}"""))
                .andExpect(status().isForbidden());
        mvc.perform(logoUpload(member, png(800, 200))).andExpect(status().isForbidden());
        mvc.perform(post(SETTINGS + "/preview").header("Authorization", "Bearer " + member)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accentColour":"#0F5C63","showCreditLine":true}"""))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/report-templates/standard/starting-point").header("Authorization", "Bearer " + member))
                .andExpect(status().isForbidden());
        mvc.perform(get(SETTINGS).header("Authorization", "Bearer " + client)).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a print logo is kept re-encoded, shown back, replaced with its old file deleted, and removed")
    void aPrintLogoIsKeptReplacedAndRemoved() throws Exception {
        firm("Print Logo Firm");

        JsonNode first = body(mvc.perform(logoUpload(admin, png(420, 140))).andExpect(status().isOk()).andReturn());
        assertThat(first.at("/printLogo/fileName").asText()).isEqualTo("Northwind_logo_print.png");
        assertThat(first.at("/printLogo/widthPx").asInt()).isEqualTo(420);
        assertThat(first.at("/printLogo/belowPrintWidth").asBoolean()).isTrue();
        String firstKey = storageKey();

        mvc.perform(get(SETTINGS + "/print-logo").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        JsonNode replaced = body(mvc.perform(logoUpload(admin, png(1800, 600))).andExpect(status().isOk()).andReturn());
        assertThat(replaced.at("/printLogo/belowPrintWidth").asBoolean()).isFalse();
        assertThat(storageKey()).isNotEqualTo(firstKey).startsWith("ws/" + workspaceId + "/report-settings/");
        assertThatThrownBy(() -> store.open(firstKey)).isInstanceOf(IOException.class);

        String secondKey = storageKey();
        JsonNode removed = body(mvc.perform(delete(SETTINGS + "/print-logo").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn());
        assertThat(removed.get("printLogo").isNull()).isTrue();
        assertThatThrownBy(() -> store.open(secondKey)).isInstanceOf(IOException.class);
        mvc.perform(get(SETTINGS + "/print-logo").header("Authorization", "Bearer " + admin))
                .andExpect(status().isNotFound());
        assertThat(db.queryForList("""
                SELECT metadata ->> 'kind' FROM app_lm_audit_event
                WHERE event_type = 'REPORT_BRANDING_UPDATED' AND workspace_id = ?::uuid ORDER BY id""", String.class,
                workspaceId)).containsExactly("logoSet", "logoSet", "logoRemoved");
    }

    @Test
    @DisplayName("a logo that is not a PNG or JPEG, or is over 2 MB, is refused and nothing is kept")
    void unreadableOrLargeLogosAreRefused() throws Exception {
        firm("Refused Logo Firm");

        assertThat(codeOf(mvc.perform(multipart(HttpMethod.PUT, SETTINGS + "/print-logo")
                        .file(new MockMultipartFile("file", "logo.pdf", "application/pdf",
                                "%PDF-1.7".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest()).andReturn())).isEqualTo("REPORT_LOGO_UNREADABLE");
        assertThat(codeOf(mvc.perform(multipart(HttpMethod.PUT, SETTINGS + "/print-logo")
                        .file(new MockMultipartFile("file", "logo.png", "image/png", new byte[3 * 1024 * 1024]))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isPayloadTooLarge()).andReturn())).isEqualTo("REPORT_LOGO_TOO_LARGE");
        assertThat(db.queryForObject("SELECT count(*) FROM app_lm_report_settings WHERE workspace_id = ?::uuid",
                Integer.class, workspaceId)).isZero();
    }

    @Test
    @DisplayName("a preview is Standard on a fictional candidate in the branding on screen, as Word or as a PDF")
    void previewsDrawTheBrandingOnScreen() throws Exception {
        firm("Preview Firm");

        MvcResult word = mvc.perform(post(SETTINGS + "/preview").param("format", "docx")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accentColour":"#7A1F2B","showCreditLine":false}"""))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .andReturn();
        DocxPackage preview = DocxPackage.read(word.getResponse().getContentAsByteArray());
        String document = new String(preview.part(DocxPackage.DOCUMENT).orElseThrow(), StandardCharsets.UTF_8);
        assertThat(document).contains("Alex Morgan", "Alok Kumar").doesNotContain("{{", "Prepared with Uncava");
        assertThat(new String(preview.part("word/styles.xml").orElseThrow(), StandardCharsets.UTF_8)).contains("7A1F2B");
        assertThat(read(admin).get("accentColour").asText()).as("a preview saves nothing").isEqualTo("#1F2A37");

        MvcResult pdf = mvc.perform(post(SETTINGS + "/preview")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accentColour":"#7A1F2B","showCreditLine":true}"""))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn();
        assertThat(pdf.getResponse().getContentAsByteArray()).isEqualTo(RecordingPdfConverter.pdfOf(DocumentFormat.DOCX));
    }

    @Test
    @DisplayName("with no converter, the page is told previews are Word only, and a PDF asked anyway is unavailable")
    void withoutAConverterPreviewsAreWordOnly() throws Exception {
        firm("No Converter Preview Firm");
        converter.unconfigure();

        assertThat(read(admin).get("pdfPreview").asBoolean()).isFalse();
        assertThat(codeOf(mvc.perform(post(SETTINGS + "/preview")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accentColour":"#1F2A37","showCreditLine":true}"""))
                .andExpect(status().isServiceUnavailable()).andReturn())).isEqualTo("DOCUMENT_PDF_UNAVAILABLE");
    }

    @Test
    @DisplayName("the starting point is Standard tagged, in the saved accent, without the credit line")
    void theStartingPointDownloads() throws Exception {
        firm("Starting Point Firm");

        MvcResult download = mvc.perform(get("/api/v1/report-templates/standard/starting-point")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"Standard confidential report.docx\"; "
                                + "filename*=UTF-8''Standard%20confidential%20report.docx"))
                .andReturn();

        String document = new String(DocxPackage.read(download.getResponse().getContentAsByteArray())
                .part(DocxPackage.DOCUMENT).orElseThrow(), StandardCharsets.UTF_8);
        assertThat(document).contains("{{candidate.name}}").doesNotContain("Prepared with Uncava");
    }

    private void firm(String name) throws Exception {
        String address = "alok@" + domain;
        workspaceId = createWorkspace(verifiedUser("Alok Kumar", address), name);
        admin = login(address);
    }

    private JsonNode read(String token) throws Exception {
        return body(mvc.perform(get(SETTINGS).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn());
    }

    private String storageKey() {
        return db.queryForObject("SELECT print_logo_storage_key FROM app_lm_report_settings WHERE workspace_id = ?::uuid",
                String.class, workspaceId);
    }

    private static RequestBuilder logoUpload(String token, byte[] png) {
        return multipart(HttpMethod.PUT, SETTINGS + "/print-logo")
                .file(new MockMultipartFile("file", "Northwind_logo_print.png", "image/png", png))
                .header("Authorization", "Bearer " + token);
    }

    private static byte[] png(int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", out);
        return out.toByteArray();
    }
}
