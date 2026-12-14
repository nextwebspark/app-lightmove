package app.lightmove.api.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.candidate.PipelineFlowSupport;
import app.lightmove.api.candidate.constant.PersonNoteKind;
import app.lightmove.api.candidate.service.PersonNoteService;
import app.lightmove.api.common.constant.NoteFormat;
import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.core.migration.model.ImportedWrite;
import app.lightmove.api.core.migration.service.ImportContext;
import app.lightmove.api.migration.constant.MigratedEntity;
import app.lightmove.api.migration.model.MigratedTarget;
import app.lightmove.api.migration.model.SourceDates;
import app.lightmove.api.migration.model.SourceRecordKey;
import app.lightmove.api.migration.service.FormerColleagueWorkspacePurge;
import app.lightmove.api.migration.service.FormerColleagues;
import app.lightmove.api.migration.service.MigrationRecords;
import app.lightmove.api.retention.service.NeverContactedErasure;
import app.lightmove.api.workspace.model.WorkspaceDeleted;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * Phase 1 of docs/data-migration.md: a person's own write is stamped now and rings the bell, while a migrated one keeps
 * the source's date and author, rings nobody, and is not erased by a retention period it could not have run.
 */
@IntegrationTest
class MigrationFoundationIntegrationTest extends PipelineFlowSupport {

    private static final Instant SOURCE_TIME = Instant.parse("2019-03-04T10:15:00Z");

    @Autowired private TransactionTemplate transactions;
    @Autowired private PersonNoteService notes;
    @Autowired private FormerColleagues colleagues;
    @Autowired private MigrationRecords records;
    @Autowired private NeverContactedErasure neverContacted;
    @Autowired private ApplicationEventPublisher events;
    @Autowired private FormerColleagueWorkspacePurge formerColleaguePurge;

    private String projectId;
    private String researcher;
    private String researcherId;
    private String candidateId;
    private UUID personId;

    @BeforeEach
    void aPositionWithACandidate() throws Exception {
        firm("Migration Firm");
        projectId = mandate("Chief Financial Officer");
        researcher = researcherOn(projectId, "sara");
        researcherId = read(researcher, "/api/v1/auth/me").get("id").asText();
        JsonNode added = add(projectId, """
                {"fullName":"Layla Haddad","status":"contacted"}""");
        candidateId = added.get("id").asText();
        personId = UUID.fromString(added.get("personId").asText());
    }

    @Test
    @DisplayName("a typed note is stamped now and rings; a migrated one keeps its date and author and rings nobody")
    void aMigratedNoteIsQuietAndKeepsItsDate() throws Exception {
        String mention = "@[sara](user:%s) please call".formatted(researcherId);
        assertThat(write(admin, "POST", candidatesUrl(projectId) + "/" + candidateId + "/notes", """
                {"kind":"general","body":"%s"}""".formatted(mention)).getResponse().getStatus()).isEqualTo(201);
        assertThat(mentionsOf(researcher)).hasSize(1);
        Instant typedAt = db.queryForObject("select max(created_at) from app_lm_person_note where person_id = ?",
                Timestamp.class, personId).toInstant();
        assertThat(typedAt).isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES));

        UUID noteId = imported(() -> {
            UUID author = colleagues.placeholderFor(workspace(), SourceSystem.BULLHORN, "u-17", "Jane Former");
            return notes.fileImported(workspace(), personId, UUID.fromString(projectId), PersonNoteKind.CALL,
                    mention + " back", NoteFormat.MARKDOWN, author);
        });

        Map<String, Object> note = db.queryForMap("select n.created_at, n.occurred_at, u.full_name, u.kind"
                + " from app_lm_person_note n join app_lm_user u on u.id = n.author_user_id where n.id = ?", noteId);
        assertThat(((Timestamp) note.get("created_at")).toInstant()).isEqualTo(SOURCE_TIME);
        assertThat(((Timestamp) note.get("occurred_at")).toInstant()).isEqualTo(SOURCE_TIME);
        assertThat(note.get("full_name")).isEqualTo("Jane Former");
        assertThat(note.get("kind")).isEqualTo("FORMER_COLLEAGUE");
        assertThat(db.queryForObject("select occurred_at from app_lm_person_activity where person_id = ?"
                + " and kind = 'NOTE_ADDED' and details ->> 'noteId' = ?", Timestamp.class, personId,
                noteId.toString()).toInstant()).isEqualTo(SOURCE_TIME);
        assertThat(db.queryForObject("select count(*) from app_lm_note_mention where note_id = ?", Long.class,
                noteId)).as("the mention is kept").isEqualTo(1);
        assertThat(mentionsOf(researcher)).as("nobody's bell rang for the migrated note").hasSize(1);
    }

    @Test
    @DisplayName("a migrated plain note is dated by its writing, and no path files a plain note with a logged time")
    void aPlainNoteNeverCarriesALoggedTime() {
        UUID noteId = imported(() -> notes.fileImported(workspace(), personId, null, PersonNoteKind.GENERAL,
                "Met at the conference", NoteFormat.PLAIN, adminUuid()));

        Map<String, Object> note = db.queryForMap("select created_at, occurred_at from app_lm_person_note"
                + " where id = ?", noteId);
        assertThat(((Timestamp) note.get("created_at")).toInstant()).isEqualTo(SOURCE_TIME);
        assertThat(note.get("occurred_at")).isNull();
        assertThatThrownBy(() -> db.update("""
                insert into app_lm_person_note (workspace_id, person_id, kind, body, author_user_id, occurred_at)
                values (?::uuid, ?, 'GENERAL', 'x', ?::uuid, now())""", workspaceId, personId, adminUuid()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("app_lm_person_note_occurrence_kind_chk");
        UUID author = adminUuid();
        assertThatThrownBy(() -> inWorkspace(() -> transactions.executeWithoutResult(status ->
                notes.fileImported(workspace(), personId, null, PersonNoteKind.GENERAL, "x", NoteFormat.PLAIN,
                        author))))
                .as("outside an import there is no imported note").isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("a former colleague is one placeholder per source user, which nobody can sign in as")
    void formerColleaguesArePlaceholders() {
        List<UUID> placeholders = imported(() -> List.of(
                colleagues.placeholderFor(workspace(), SourceSystem.INVENIAS, "42", "Omar Gone"),
                colleagues.placeholderFor(workspace(), SourceSystem.INVENIAS, "42", "Omar Renamed"),
                colleagues.placeholderFor(workspace(), SourceSystem.INVENIAS, "43", "Omar Gone")));

        assertThat(placeholders.get(0)).isEqualTo(placeholders.get(1)).isNotEqualTo(placeholders.get(2));
        Map<String, Object> user = db.queryForMap("select email, password_hash, full_name from app_lm_user"
                + " where id = ?", placeholders.getFirst());
        assertThat((String) user.get("email")).endsWith("@former.uncava.invalid");
        assertThat(user.get("password_hash")).isNull();
        assertThat(user.get("full_name")).isEqualTo("Omar Gone");
        assertThat(db.queryForObject("select count(*) from app_lm_workspace_member where user_id = ?", Long.class,
                placeholders.getFirst())).isZero();
        assertThatThrownBy(() -> db.update("""
                insert into app_lm_user (email, full_name, status, kind)
                values ('omar.gone@acme.example', 'Omar Gone', 'ACTIVE', 'FORMER_COLLEAGUE')"""))
                .as("a placeholder never holds a real address").isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("app_lm_user_service_chk");

        UUID deletedBy = adminUuid();
        inWorkspace(() -> transactions.executeWithoutResult(status ->
                events.publishEvent(new WorkspaceDeleted(workspace(), deletedBy, Instant.now()))));
        assertThat(db.queryForObject("select full_name from app_lm_user where id = ?", String.class,
                placeholders.getFirst())).as("a deleted workspace may still be restored").isEqualTo("Omar Gone");

        inWorkspace(() -> formerColleaguePurge.beforePurge(workspace()));
        inWorkspace(() -> formerColleaguePurge.beforePurge(workspace()));
        assertThat(db.queryForList("select full_name from app_lm_user where id = any (?)", String.class,
                (Object) placeholders.toArray(UUID[]::new))).as("its purge takes their names, as often as it runs")
                .containsOnly("Former member");
    }

    @Test
    @DisplayName("a migrated note names only a member or a former colleague of its own workspace")
    void anAuthorFromElsewhereIsRefused() {
        UUID ownColleague = imported(() -> colleagues.placeholderFor(workspace(), SourceSystem.EZEKIA, "u-1",
                "Rita Own"));
        UUID elsewhere = db.queryForObject("""
                insert into app_lm_user (email, full_name, status, kind)
                values ('former-' || gen_random_uuid() || '@former.uncava.invalid', 'Rita Elsewhere', 'ACTIVE',
                        'FORMER_COLLEAGUE')
                returning id""", UUID.class);

        assertThat(imported(() -> notes.fileImported(workspace(), personId, null, PersonNoteKind.GENERAL,
                "By our own colleague", NoteFormat.PLAIN, ownColleague))).isNotNull();
        assertThat(imported(() -> notes.fileImported(workspace(), personId, null, PersonNoteKind.GENERAL,
                "By a member", NoteFormat.PLAIN, adminUuid()))).isNotNull();
        assertThatThrownBy(() -> imported(() -> notes.fileImported(workspace(), personId, null,
                PersonNoteKind.GENERAL, "Borrowed author", NoteFormat.PLAIN, elsewhere)))
                .as("another workspace's placeholder").isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("loading a record again finds its row; a record that became another row is refused")
    void theSourceMapIsIdempotent() {
        SourceRecordKey source = new SourceRecordKey(SourceSystem.CLOCKWORK, "person", "p-1");
        MigratedTarget person = new MigratedTarget(MigratedEntity.PERSON, personId, personId);

        imported(() -> records.remember(workspace(), source, person, SourceDates.UNKNOWN));
        imported(() -> records.remember(workspace(), source, person, new SourceDates(SOURCE_TIME, SOURCE_TIME)));

        assertThat(db.queryForObject("select count(*) from app_lm_migration_record where workspace_id = ?::uuid",
                Long.class, workspaceId)).isEqualTo(1);
        assertThat(db.queryForObject("select original_created_at from app_lm_migration_record"
                + " where workspace_id = ?::uuid", Timestamp.class, workspaceId).toInstant()).isEqualTo(SOURCE_TIME);
        assertThatThrownBy(() -> imported(() -> records.remember(workspace(), source,
                new MigratedTarget(MigratedEntity.PERSON, UUID.randomUUID(), null), SourceDates.UNKNOWN)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> db.update("""
                insert into app_lm_migration_record (workspace_id, source_system, source_entity, source_id,
                    target_entity, target_id)
                values (?::uuid, 'CLOCKWORK', 'person', 'p-2', 'PERSON', ?)""", workspaceId, personId))
                .as("a person's own record names them").isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("app_lm_migration_record_person_chk");
    }

    @Test
    @DisplayName("a migrated person's never-contacted period runs from the import, not from the source's date")
    void retentionCountsFromTheImport() throws Exception {
        String archived = mandate("Group Treasurer");
        db.update("update app_lm_workspace set never_contacted_auto_erase = true where id = ?", workspace());
        String quiet = add(archived, """
                {"fullName":"Quiet Quentin"}""").get("personId").asText();
        db.update("update app_lm_project set archived_at = now() - interval '7 months', archived_by = ?::uuid"
                + " where id = ?::uuid", adminUuid(), archived);
        db.update("update app_lm_person set created_at = ? where id = ?::uuid", Timestamp.from(SOURCE_TIME), quiet);
        UUID quietId = UUID.fromString(quiet);
        SourceRecordKey source = new SourceRecordKey(SourceSystem.THRIVE, "person", "t-9");
        imported(() -> records.remember(workspace(), source, MigratedTarget.person(quietId),
                new SourceDates(SOURCE_TIME, null)));

        neverContacted.eraseAt(Instant.now());
        assertThat(db.queryForObject("select count(*) from app_lm_person where id = ?", Long.class, quietId))
                .as("imported today, so their six months have only begun").isEqualTo(1);

        db.update("update app_lm_migration_record set imported_at = now() - interval '7 months'"
                + " where person_id = ?", quietId);
        imported(() -> records.remember(workspace(), source, MigratedTarget.person(quietId),
                new SourceDates(SOURCE_TIME, Instant.now().minusSeconds(60))));
        assertThat(db.queryForObject("select imported_at < now() - interval '6 months' from app_lm_migration_record"
                + " where person_id = ?", Boolean.class, quietId)).as("loading again is no contact").isTrue();
        neverContacted.eraseAt(Instant.now());
        assertThat(db.queryForObject("select count(*) from app_lm_person where id = ?", Long.class, quietId))
                .as("six months after the import, never contacted").isZero();
        assertThat(db.queryForObject("select count(*) from app_lm_migration_record where person_id = ?", Long.class,
                quietId)).as("their source ids go with them").isZero();
    }

    private <T> T imported(Supplier<T> work) {
        return inWorkspace(() -> ImportContext.call(new ImportedWrite(SourceSystem.BULLHORN, SOURCE_TIME),
                () -> transactions.execute(status -> work.get())));
    }

    private UUID workspace() {
        return UUID.fromString(workspaceId);
    }

    private UUID adminUuid() {
        return db.queryForObject("select id from app_lm_user where email = ?", UUID.class, "alok@" + domain);
    }

    private JsonNode read(String token, String url) throws Exception {
        return body(mvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn());
    }

    private List<JsonNode> mentionsOf(String token) throws Exception {
        List<JsonNode> rows = new ArrayList<>();
        read(token, "/api/v1/me/notifications?filter=all").get("items").forEach(row -> {
            if (row.get("kind").asText().equals("mentioned")) {
                rows.add(row);
            }
        });
        return rows;
    }
}
