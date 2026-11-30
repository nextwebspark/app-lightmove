package app.lightmove.api.migration.repository;

import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.migration.constant.BundleState;
import app.lightmove.api.migration.model.BundleReport;
import app.lightmove.api.migration.model.CheckClaim;
import app.lightmove.api.migration.model.HeldBundle;
import app.lightmove.api.migration.model.Migration;
import app.lightmove.api.migration.model.MigrationDraft;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

/**
 * The migrations (V266): a platform table, read and written from the console and by the check worker, never from a
 * workspace. The names it joins in are the workspaces' and the people's, read off global tables.
 */
@Repository
@RequiredArgsConstructor
public class MigrationRepository {

    private static final String COLUMNS = """
            SELECT m.*, firm.name AS firm_name, sandbox.name AS sandbox_name, creator.full_name AS created_by_name,
                   uploader.full_name AS uploaded_by_name, stepper.full_name AS last_step_by_name
              FROM app_lm_migration m
              JOIN app_lm_workspace firm ON firm.id = m.firm_workspace_id
              LEFT JOIN app_lm_workspace sandbox ON sandbox.id = m.sandbox_workspace_id
              LEFT JOIN app_lm_user creator ON creator.id = m.created_by_user_id
              LEFT JOIN app_lm_user uploader ON uploader.id = m.uploaded_by_user_id
              LEFT JOIN app_lm_user stepper ON stepper.id = m.last_step_by_user_id
            """;

    private final JdbcClient jdbc;
    private final ObjectMapper json;

    public int nextRefNumber() {
        return jdbc.sql("SELECT nextval(pg_get_serial_sequence('app_lm_migration', 'ref_number'))::int")
                .query(Integer.class)
                .single();
    }

    public UUID insert(MigrationDraft draft, int refNumber, UUID serviceUserId, UUID sandboxWorkspaceId) {
        return jdbc.sql("""
                        INSERT INTO app_lm_migration (ref_number, firm_workspace_id, sandbox_workspace_id,
                                                      service_user_id, source_system, label, created_by_user_id,
                                                      last_step_by_user_id)
                        VALUES (:refNumber, :firm, :sandbox, :serviceUser, :source, :label, :createdBy, :createdBy)
                        RETURNING id
                        """)
                .param("refNumber", refNumber)
                .param("firm", draft.firmWorkspaceId())
                .param("sandbox", sandboxWorkspaceId)
                .param("serviceUser", serviceUserId)
                .param("source", draft.source().name())
                .param("label", draft.label())
                .param("createdBy", draft.createdBy())
                .query(UUID.class)
                .single();
    }

    public List<Migration> newestFirst() {
        return jdbc.sql(COLUMNS + " ORDER BY m.last_step_at DESC, m.ref_number DESC")
                .query(this::migrationOf)
                .list();
    }

    public Optional<Migration> find(UUID migrationId) {
        return jdbc.sql(COLUMNS + " WHERE m.id = :id")
                .param("id", migrationId)
                .query(this::migrationOf)
                .optional();
    }

    /** Held until the caller's transaction ends, so an upload's start, parts and finish are taken one at a time. */
    public Optional<HeldBundle> lockBundle(UUID migrationId) {
        return jdbc.sql("SELECT bundle_state, bundle_upload_id FROM app_lm_migration WHERE id = :id FOR UPDATE")
                .param("id", migrationId)
                .query((row, index) -> new HeldBundle(BundleState.valueOf(row.getString("bundle_state")),
                        row.getObject("bundle_upload_id", UUID.class)))
                .optional();
    }

    public void startUpload(UUID migrationId, UUID uploadId, String fileName, long sizeBytes, UUID uploadedBy) {
        jdbc.sql("""
                        UPDATE app_lm_migration
                           SET bundle_state = 'UPLOADING', bundle_upload_id = :uploadId, bundle_file_name = :fileName,
                               bundle_size_bytes = :size,
                               bundle_sha256 = NULL, uploaded_by_user_id = :by, uploaded_at = NULL, report = NULL,
                               checked_at = NULL, check_attempts = 0, check_claimed_at = NULL,
                               last_step_by_user_id = :by, last_step_at = now()
                         WHERE id = :id
                        """)
                .param("uploadId", uploadId)
                .param("fileName", fileName)
                .param("size", sizeBytes)
                .param("by", uploadedBy)
                .param("id", migrationId)
                .update();
    }

    public void queueCheck(UUID migrationId, UUID uploadedBy) {
        jdbc.sql("""
                        UPDATE app_lm_migration
                           SET bundle_state = 'QUEUED', uploaded_at = now(), check_attempts = 0,
                               last_step_by_user_id = :by, last_step_at = now()
                         WHERE id = :id
                        """)
                .param("by", uploadedBy)
                .param("id", migrationId)
                .update();
    }

    /**
     * The oldest bundle waiting for a check, or one whose check stopped touching it before {@code staleBefore}, taken
     * by this instance. A check that has been taken three times is given up by {@link #giveUpStaleChecks} instead.
     */
    public Optional<CheckClaim> claimCheck(Instant staleBefore, int maxAttempts) {
        return jdbc.sql("""
                        UPDATE app_lm_migration
                           SET bundle_state = 'CHECKING', check_claimed_at = now(), check_attempts = check_attempts + 1
                         WHERE id = (SELECT id FROM app_lm_migration
                                      WHERE check_attempts < :maxAttempts
                                        AND (bundle_state = 'QUEUED'
                                             OR (bundle_state = 'CHECKING' AND check_claimed_at < :staleBefore))
                                      ORDER BY uploaded_at
                                      LIMIT 1
                                      FOR UPDATE SKIP LOCKED)
                        RETURNING id, check_attempts, bundle_upload_id
                        """)
                .param("maxAttempts", maxAttempts)
                .param("staleBefore", Timestamp.from(staleBefore))
                .query((row, index) -> new CheckClaim(row.getObject("id", UUID.class), row.getInt("check_attempts"),
                        row.getObject("bundle_upload_id", UUID.class)))
                .optional();
    }

    /** Wider than the claim, never narrower: what the drainer asks before standing down. */
    public boolean isCheckWaiting(Instant staleBefore, int maxAttempts) {
        return Boolean.TRUE.equals(jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM app_lm_migration
                                        WHERE check_attempts < :maxAttempts
                                          AND (bundle_state = 'QUEUED'
                                               OR (bundle_state = 'CHECKING' AND check_claimed_at < :staleBefore)))
                        """)
                .param("maxAttempts", maxAttempts)
                .param("staleBefore", Timestamp.from(staleBefore))
                .query(Boolean.class)
                .single());
    }

    public int giveUpStaleChecks(Instant staleBefore, int maxAttempts) {
        return jdbc.sql("""
                        UPDATE app_lm_migration SET bundle_state = 'FAILED', checked_at = now()
                         WHERE bundle_state = 'CHECKING' AND check_claimed_at < :staleBefore
                           AND check_attempts >= :maxAttempts
                        """)
                .param("staleBefore", Timestamp.from(staleBefore))
                .param("maxAttempts", maxAttempts)
                .update();
    }

    /**
     * A long check says it is still alive, so no other instance takes it as stale. False once the claim is lost. Run
     * inside a staging transaction, its row lock holds a reclaim off until that batch commits.
     */
    public boolean touchCheck(CheckClaim claim) {
        return jdbc.sql("""
                        UPDATE app_lm_migration SET check_claimed_at = now()
                         WHERE id = :id AND bundle_state = 'CHECKING' AND check_attempts = :attempt
                           AND bundle_upload_id = :upload
                        """)
                .param("id", claim.migrationId())
                .param("attempt", claim.attempt())
                .param("upload", claim.uploadId())
                .update() > 0;
    }

    /** Only while this check still holds it: a check that lost its claim writes nothing. */
    public boolean finishCheck(CheckClaim claim, BundleState outcome, @Nullable String sha256,
                               @Nullable BundleReport report) {
        return jdbc.sql("""
                        UPDATE app_lm_migration
                           SET bundle_state = :outcome, bundle_sha256 = :sha256, report = CAST(:report AS jsonb),
                               checked_at = now(), check_claimed_at = NULL, last_step_at = now()
                         WHERE id = :id AND bundle_state = 'CHECKING' AND check_attempts = :attempt
                           AND bundle_upload_id = :upload
                        """)
                .param("outcome", outcome.name())
                .param("sha256", sha256)
                .param("report", report == null ? null : json.writeValueAsString(report))
                .param("id", claim.migrationId())
                .param("attempt", claim.attempt())
                .param("upload", claim.uploadId())
                .update() > 0;
    }

    private Migration migrationOf(ResultSet row, int rowNumber) throws SQLException {
        String report = row.getString("report");
        return new Migration(row.getObject("id", UUID.class), row.getInt("ref_number"),
                row.getObject("firm_workspace_id", UUID.class), row.getString("firm_name"),
                row.getObject("sandbox_workspace_id", UUID.class), row.getString("sandbox_name"),
                row.getObject("service_user_id", UUID.class), SourceSystem.valueOf(row.getString("source_system")),
                row.getString("label"), row.getString("created_by_name"), instantOf(row, "created_at"),
                BundleState.valueOf(row.getString("bundle_state")), row.getObject("bundle_upload_id", UUID.class),
                row.getString("bundle_file_name"),
                row.getObject("bundle_size_bytes", Long.class), row.getString("bundle_sha256"),
                row.getObject("uploaded_by_user_id", UUID.class), row.getString("uploaded_by_name"),
                instantOf(row, "uploaded_at"), instantOf(row, "checked_at"),
                report == null ? null : json.readValue(report, BundleReport.class),
                row.getString("last_step_by_name"), instantOf(row, "last_step_at"));
    }

    private static @Nullable Instant instantOf(ResultSet row, String column) throws SQLException {
        Timestamp at = row.getTimestamp(column);
        return at == null ? null : at.toInstant();
    }
}
