package app.lightmove.api.workspace.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.lightmove.api.core.audit.constant.AuditEventType;
import app.lightmove.api.core.audit.constant.AuditOutcome;
import app.lightmove.api.core.audit.constant.AuthEventType;
import app.lightmove.api.core.audit.constant.CandidateRemovalReason;
import app.lightmove.api.core.audit.constant.PersonErasureReason;
import app.lightmove.api.core.audit.constant.PlatformEventType;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.constant.SecurityEventType;
import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.workspace.constant.WorkspaceMode;
import app.lightmove.api.workspace.model.AuditLine;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AuditLogPhrasingTest {

    private static final String SECRET = "secret-value@leak.example";
    private static final List<String> NEVER_ON_SCREEN = List.of("triage", "seat", "grant", "enrich", "nylas",
            "contactout", "bright data", "apollo");

    private final AuditLogPhrasing phrasing = new AuditLogPhrasing();

    @Test
    @DisplayName("every known type phrases from allowlisted keys alone, and no line carries an internal word")
    void everyTypePhrasesSafely() {
        Map<String, Object> metadata = new HashMap<>();
        for (String key : List.of("email", "name", "fullName", "companyName", "domain", "slug", "endpoint",
                "adminConsentTenant", "removedUserId", "ownerUserId", "keyId", "credentialId", "clientId")) {
            metadata.put(key, SECRET);
        }
        allCodes().forEach(code -> {
            for (AuditOutcome outcome : AuditOutcome.values()) {
                for (WorkspaceMode mode : WorkspaceMode.values()) {
                    String line = phrasing.phrase(new AuditLine(code, outcome, metadata, null, mode));
                    assertThat(line).as(code).isNotBlank().doesNotContain(SECRET);
                    assertThat(NEVER_ON_SCREEN).as(code + ": " + line)
                            .noneMatch(word -> line.toLowerCase().contains(word));
                }
            }
        });
    }

    @Test
    @DisplayName("a key off the allowlist cannot be read, so no phrase can quote an email or a name")
    void forbiddenKeysAreUnreadable() {
        AuditLine line = new AuditLine("MEMBER_INVITED", AuditOutcome.SUCCESS, Map.of("email", SECRET), null,
                WorkspaceMode.COMPANY);
        assertThat(AuditLine.READABLE_KEYS).doesNotContain("email", "name", "fullName", "companyName");
        assertThatThrownBy(() -> line.text("email")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("lines name the resolved target and speak the workspace's own words")
    void phrasesNameTheirTarget() {
        assertThat(phrase("MEMBER_ROLE_CHANGED", Map.of("from", "MEMBER", "to", "ADMIN,MEMBER"), "Mira Saleh",
                WorkspaceMode.COMPANY)).isEqualTo("Changed Mira Saleh's roles from Member to Admin and Member");
        assertThat(phrase("MEMBER_INVITED", Map.of("type", "client"), "omar@client.example", WorkspaceMode.AGENCY))
                .isEqualTo("Invited omar@client.example as a client contact");
        assertThat(phrase("MEMBER_INVITED", Map.of("type", "client"), null, WorkspaceMode.COMPANY))
                .isEqualTo("Invited someone as a hiring manager");
        assertThat(phrase("COMPANIES_EXPORTED", Map.of("rows", "12", "stage", "shortlisted"), null,
                WorkspaceMode.COMPANY)).isEqualTo("Exported 12 companies from Shortlisted");
        assertThat(phrase("LOGIN_SUCCEEDED", Map.of("secondFactor", "TOTP"), null, WorkspaceMode.COMPANY))
                .isEqualTo("Signed in with two-factor authentication");
        assertThat(phrase("OAUTH_LOGIN_SUCCEEDED", Map.of("provider", "linkedin"), null, WorkspaceMode.COMPANY))
                .isEqualTo("Signed in with LinkedIn");
    }

    @Test
    @DisplayName("an unphrased type reads as its own name in the screens' words; an unknown one as Other activity")
    void unphrasedTypes() {
        assertThat(AuditLogPhrasing.humanised("TRIAGE_COMPANY_MOVED")).isEqualTo("Company moved");
        assertThat(AuditLogPhrasing.humanised("PERSON_NOTE_ADDED")).isEqualTo("Candidate note added");
        assertThat(phrase("NOT_A_REAL_TYPE", Map.of(), null, WorkspaceMode.COMPANY)).isEqualTo("Other activity");
    }

    @Test
    @DisplayName("an erasure says which rule deleted the candidate, and an admin's own says none")
    void erasuresNameTheirRule() {
        assertThat(phrase("PERSON_ERASED", Map.of("reason", PersonErasureReason.RETENTION.value()), null,
                WorkspaceMode.COMPANY)).isEqualTo("Permanently deleted a candidate past the retention period");
        assertThat(phrase("PERSON_ERASED", Map.of("reason", PersonErasureReason.NEVER_CONTACTED.value()), null,
                WorkspaceMode.COMPANY))
                .isEqualTo("Automatically deleted a candidate never contacted within the retention period");
        assertThat(phrase("PERSON_ERASED", Map.of("reason", PersonErasureReason.SUPPRESSED_PROFILE.value()), null,
                WorkspaceMode.COMPANY))
                .isEqualTo("Automatically deleted a candidate whose research named someone on the suppression list");
        assertThat(phrase("PERSON_ERASED", Map.of(), null, WorkspaceMode.COMPANY))
                .isEqualTo("Permanently deleted a candidate");
        assertThat(phrase("CANDIDATE_REMOVED", Map.of("reason", CandidateRemovalReason.SUPPRESSED_PROFILE.value()),
                null, WorkspaceMode.COMPANY))
                .isEqualTo("Automatically took a candidate off a position: research named someone on the suppression list");
        assertThat(phrase("CANDIDATE_REMOVED", Map.of(), null, WorkspaceMode.COMPANY)).isEqualTo("Candidate removed");
    }

    @Test
    @DisplayName("an export or an erasure names the request it answered, so the log doubles as the request record")
    void dataRequestsAreNamed() {
        assertThat(phrase("PERSON_ERASED", Map.of("requestReference", "DSR-14", "requestReceivedOn", "2026-12-01"),
                null, WorkspaceMode.COMPANY)).isEqualTo("Permanently deleted a candidate (request DSR-14, received 1 Dec 2026)");
        assertThat(phrase("PERSON_SUBJECT_ACCESS_EXPORTED", Map.of("requestReceivedOn", "2026-12-01"), null,
                WorkspaceMode.COMPANY))
                .isEqualTo("Started an export of everything held on a candidate (request received 1 Dec 2026)");
        assertThat(phrase("PERSON_SUBJECT_ACCESS_EXPORTED", Map.of("requestReference", "SAR/7"), null,
                WorkspaceMode.COMPANY)).isEqualTo("Started an export of everything held on a candidate (request SAR/7)");
    }

    @Test
    @DisplayName("a document downloaded as a PDF says so; one previewed or downloaded as it is does not")
    void documentDownloadsNameTheirFormat() {
        assertThat(phrase("PERSON_DOCUMENT_DOWNLOADED", Map.of("preview", "false", "format", "pdf"), null,
                WorkspaceMode.COMPANY)).isEqualTo("Downloaded a candidate's document as a PDF");
        assertThat(phrase("PERSON_DOCUMENT_DOWNLOADED", Map.of("preview", "false", "format", "original"), null,
                WorkspaceMode.COMPANY)).isEqualTo("Downloaded a candidate's document");
        assertThat(phrase("PERSON_DOCUMENT_DOWNLOADED", Map.of("preview", "true"), null, WorkspaceMode.COMPANY))
                .isEqualTo("Previewed a candidate's document");
    }

    private String phrase(String code, Map<String, Object> metadata, String targetName, WorkspaceMode mode) {
        return phrasing.phrase(new AuditLine(code, AuditOutcome.SUCCESS, metadata, targetName, mode));
    }

    private static Stream<String> allCodes() {
        return Stream.of(AuthEventType.values(), WorkspaceEventType.values(), ProjectEventType.values(),
                        SecurityEventType.values(), PlatformEventType.values())
                .flatMap(Arrays::stream)
                .map(AuditEventType::code);
    }
}
