package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PrivacyEmailKind;
import app.lightmove.api.candidate.dto.PrivacyEmailTemplateResponse;
import app.lightmove.api.candidate.dto.UpdatePrivacyEmailTemplateRequest;
import app.lightmove.api.candidate.model.PrivacyEmailWords;
import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A firm's own words for a privacy email (#1477); the frame around them is Uncava's, added as the email leaves. */
@Service
@RequiredArgsConstructor
public class PrivacyEmailTemplateService {

    private static final Pattern LINE_BREAK = Pattern.compile("\\R");

    private final NamedParameterJdbcTemplate jdbc;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PrivacyEmailTemplateResponse templateOf(UUID workspaceId, PrivacyEmailKind kind) {
        return heldOf(workspaceId, kind)
                .map(held -> responseOf(kind, held.subject(), held.body(), true, held.updatedByName(), held.updatedAt()))
                .orElseGet(() -> responseOf(kind, kind.defaultSubject(), kind.defaultBody(), false, null, null));
    }

    /** The words a kind goes out in, the firm's or Uncava's: read once per batch, filled per recipient. */
    @Transactional(readOnly = true)
    public PrivacyEmailWords wordsOf(UUID workspaceId, PrivacyEmailKind kind) {
        return heldOf(workspaceId, kind)
                .map(held -> new PrivacyEmailWords(held.subject(), held.body(), true))
                .orElseGet(() -> new PrivacyEmailWords(kind.defaultSubject(), kind.defaultBody(), false));
    }

    @Transactional
    public PrivacyEmailTemplateResponse change(UUID actorId, UUID workspaceId, PrivacyEmailKind kind,
                                               UpdatePrivacyEmailTemplateRequest request,
                                               HttpServletRequest httpRequest) {
        String subject = request.subject().strip();
        String body = request.body().strip();
        if (LINE_BREAK.matcher(subject).find()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "subject", "Keep the subject on one line");
        }
        requireKnownVariables(kind, "subject", subject);
        requireKnownVariables(kind, "body", body);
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

    private static void requireKnownVariables(PrivacyEmailKind kind, String field, String text) {
        Matcher matcher = PrivacyEmailWords.VARIABLE.matcher(text);
        while (matcher.find()) {
            if (!kind.variables().contains(matcher.group(1))) {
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
        return new PrivacyEmailTemplateResponse(kind.value(), subject, body, custom, kind.defaultSubject(),
                kind.defaultBody(), kind.variables(), updatedByName, updatedAt);
    }

    private record HeldTemplate(String subject, String body, String updatedByName, Instant updatedAt) {}
}
