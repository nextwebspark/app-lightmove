package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PrivacyEmailKind;
import app.lightmove.api.candidate.dto.PrivacyEmailTemplateResponse;
import app.lightmove.api.candidate.dto.UpdatePrivacyEmailTemplateRequest;
import app.lightmove.api.candidate.model.FilledPrivacyEmail;
import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A firm's own words for the consent renewal email (#1477), edited in Settings. Only the words are the firm's: the frame
 * around them — the firm named as controller, the Choose your answer button, the notice and rights line, the footer —
 * is Uncava's and is added as the email leaves. A {@code {{name}}} the email cannot fill is refused at save, never sent.
 */
@Service
@RequiredArgsConstructor
public class PrivacyEmailTemplateService {

    static final List<String> RENEWAL_VARIABLES = List.of("firstName", "firmName", "agreedOn", "endsOn", "months");
    static final String DEFAULT_RENEWAL_SUBJECT = "Your consent to keep your details ends on {{endsOn}}";
    static final String DEFAULT_RENEWAL_BODY = """
            Dear {{firstName}},

            On {{agreedOn}} you agreed that {{firmName}} could keep your details on file for future roles. That consent \
            ends on {{endsOn}}.

            Would you like us to keep them for another {{months}} months? If you don't answer, your consent ends on that \
            day and nothing else changes.""";
    private static final Pattern VARIABLE = Pattern.compile("\\{\\{\\s*([A-Za-z]+)\\s*}}");

    private final NamedParameterJdbcTemplate jdbc;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PrivacyEmailTemplateResponse templateOf(UUID workspaceId, PrivacyEmailKind kind) {
        return heldOf(workspaceId, kind)
                .map(held -> responseOf(kind, held.subject(), held.body(), true, held.updatedByName(), held.updatedAt()))
                .orElseGet(() -> responseOf(kind, DEFAULT_RENEWAL_SUBJECT, DEFAULT_RENEWAL_BODY, false, null, null));
    }

    /** The words a renewal goes out in, the firm's or the default, with every variable filled. */
    @Transactional(readOnly = true)
    public FilledPrivacyEmail renewalOf(UUID workspaceId, Map<String, String> values) {
        Optional<HeldTemplate> held = heldOf(workspaceId, PrivacyEmailKind.CONSENT_RENEWAL);
        return new FilledPrivacyEmail(fill(held.map(HeldTemplate::subject).orElse(DEFAULT_RENEWAL_SUBJECT), values),
                fill(held.map(HeldTemplate::body).orElse(DEFAULT_RENEWAL_BODY), values), held.isPresent());
    }

    @Transactional
    public PrivacyEmailTemplateResponse change(UUID actorId, UUID workspaceId, PrivacyEmailKind kind,
                                               UpdatePrivacyEmailTemplateRequest request,
                                               HttpServletRequest httpRequest) {
        String subject = request.subject().strip();
        String body = request.body().strip();
        requireKnownVariables("subject", subject);
        requireKnownVariables("body", body);
        jdbc.update("""
                INSERT INTO app_lm_workspace_privacy_email_template (workspace_id, kind, subject, body, updated_by)
                VALUES (:workspaceId, :kind, :subject, :body, :actorId)
                ON CONFLICT (workspace_id, kind) DO UPDATE SET subject = EXCLUDED.subject, body = EXCLUDED.body,
                    updated_by = EXCLUDED.updated_by
                """, new MapSqlParameterSource("workspaceId", workspaceId).addValue("kind", kind.name())
                .addValue("subject", subject).addValue("body", body).addValue("actorId", actorId));
        auditChange(actorId, workspaceId, kind, "edited", httpRequest);
        return templateOf(workspaceId, kind);
    }

    /** Back to Uncava's words; a workspace on them already records nothing. */
    @Transactional
    public PrivacyEmailTemplateResponse reset(UUID actorId, UUID workspaceId, PrivacyEmailKind kind,
                                              HttpServletRequest httpRequest) {
        int removed = jdbc.update("""
                DELETE FROM app_lm_workspace_privacy_email_template WHERE workspace_id = :workspaceId AND kind = :kind
                """, new MapSqlParameterSource("workspaceId", workspaceId).addValue("kind", kind.name()));
        if (removed > 0) {
            auditChange(actorId, workspaceId, kind, "reset", httpRequest);
        }
        return templateOf(workspaceId, kind);
    }

    static String fill(String text, Map<String, String> values) {
        Matcher matcher = VARIABLE.matcher(text);
        StringBuilder filled = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(filled, Matcher.quoteReplacement(values.getOrDefault(matcher.group(1), "")));
        }
        return matcher.appendTail(filled).toString();
    }

    private static void requireKnownVariables(String field, String text) {
        Matcher matcher = VARIABLE.matcher(text);
        while (matcher.find()) {
            if (!RENEWAL_VARIABLES.contains(matcher.group(1))) {
                throw ApiException.withField(ErrorCode.VALIDATION_FAILED, field, "Use only the variables offered");
            }
        }
    }

    private void auditChange(UUID actorId, UUID workspaceId, PrivacyEmailKind kind, String change,
                             HttpServletRequest httpRequest) {
        audit.event(WorkspaceEventType.WORKSPACE_UPDATED)
                .actor(actorId).workspace(workspaceId).from(httpRequest)
                .detail("section", "privacyEmailTemplate")
                .detail("kind", kind.value())
                .detail("changed", change)
                .record();
    }

    private Optional<HeldTemplate> heldOf(UUID workspaceId, PrivacyEmailKind kind) {
        return jdbc.query("""
                SELECT t.subject, t.body, u.full_name AS updated_by_name, t.updated_at
                FROM app_lm_workspace_privacy_email_template t
                LEFT JOIN app_lm_user u ON u.id = t.updated_by
                WHERE t.workspace_id = :workspaceId AND t.kind = :kind
                """, new MapSqlParameterSource("workspaceId", workspaceId).addValue("kind", kind.name()),
                (row, index) -> new HeldTemplate(row.getString("subject"), row.getString("body"),
                        row.getString("updated_by_name"), row.getTimestamp("updated_at").toInstant()))
                .stream().findFirst();
    }

    private static PrivacyEmailTemplateResponse responseOf(PrivacyEmailKind kind, String subject, String body,
                                                           boolean custom, String updatedByName, Instant updatedAt) {
        return new PrivacyEmailTemplateResponse(kind.value(), subject, body, custom, DEFAULT_RENEWAL_SUBJECT,
                DEFAULT_RENEWAL_BODY, RENEWAL_VARIABLES, updatedByName, updatedAt);
    }

    private record HeldTemplate(String subject, String body, String updatedByName, Instant updatedAt) {}
}
