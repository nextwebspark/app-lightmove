package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.ConsentAnsweredVia;
import app.lightmove.api.candidate.constant.ConsentChannel;
import app.lightmove.api.candidate.constant.ConsentChoiceStanding;
import app.lightmove.api.candidate.constant.ConsentEventAction;
import app.lightmove.api.candidate.constant.ConsentEventVia;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.ConsentStatus;
import app.lightmove.api.candidate.constant.ContactStopKind;
import app.lightmove.api.candidate.model.ConsentPriorState;
import app.lightmove.api.candidate.model.ConsentProof;
import app.lightmove.api.candidate.model.ConsentRegisterRow;
import app.lightmove.api.candidate.model.ObjectionRegisterRow;
import app.lightmove.api.candidate.model.PersonConsent;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** Reads and writes a person's consents and their append-only history (V223), and what a recorded proof holds (V280). */
@Component
@RequiredArgsConstructor
class PersonConsentStore {

    private static final String COLUMNS = """
            id, person_id, purpose, project_id, status, requested_at, requested_by, request_link_id,
            request_expires_at, answered_at, answered_via, valid_until, client_named, wording_version, wording,
            request_wording_version, request_wording, request_client_named, request_months, answered_channel,
            evidence_document_id, evidence_text, notice_version, evidence_note_id, evidence_document_ids""";

    /** A yes, or a no while their objection stands. */
    private static final String STANDING_ANSWER = """
            (c.status = 'GIVEN' OR c.status IN ('DECLINED', 'WITHDRAWN') AND p.do_not_contact_source IS NOT NULL)""";

    private final NamedParameterJdbcTemplate jdbc;

    List<PersonConsent> consentsOf(UUID personId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM app_lm_person_consent WHERE person_id = :personId"
                + " ORDER BY purpose, created_at", new MapSqlParameterSource("personId", personId), this::consentOf);
    }

    Map<UUID, List<PersonConsent>> consentsOfEach(Collection<UUID> personIds) {
        Map<UUID, List<PersonConsent>> byPerson = new LinkedHashMap<>();
        personIds.forEach(id -> byPerson.put(id, new ArrayList<>()));
        if (personIds.isEmpty()) {
            return byPerson;
        }
        jdbc.query("SELECT " + COLUMNS + " FROM app_lm_person_consent WHERE person_id IN (:personIds)",
                new MapSqlParameterSource("personIds", personIds), this::consentOf)
                .forEach(consent -> byPerson.get(consent.personId()).add(consent));
        return byPerson;
    }

    /**
     * The register's lines, at most {@code limit}; a position narrows it to the consents for it. Who recorded an answer
     * given another way is the colleague named on its latest recording.
     */
    List<ConsentRegisterRow> registerOf(UUID workspaceId, UUID projectId, int limit) {
        MapSqlParameterSource parameters = new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("projectId", projectId)
                .addValue("limit", limit);
        return jdbc.query("""
                SELECT c.person_id, p.full_name AS person_name, c.purpose, pr.position_title,
                       CASE WHEN c.answered_at IS NULL THEN c.request_client_named ELSE c.client_named END
                           AS client_named,
                       c.status, c.requested_at, u.full_name AS requested_by_name, c.answered_at, c.answered_via,
                       c.valid_until, COALESCE(c.wording_version, c.request_wording_version) AS wording_version,
                       COALESCE(c.wording, c.request_wording) AS wording, c.answered_channel, c.notice_version,
                       c.evidence_document_id IS NOT NULL AS evidence_document, c.evidence_text IS NOT NULL
                           AS evidence_words, c.evidence_note_id IS NOT NULL AS evidence_note,
                       cardinality(c.evidence_document_ids) AS evidence_files, recorder.full_name AS recorded_by_name
                FROM app_lm_person_consent c
                JOIN app_lm_person p ON p.id = c.person_id
                LEFT JOIN app_lm_project pr ON pr.id = c.project_id
                LEFT JOIN app_lm_user u ON u.id = c.requested_by
                LEFT JOIN LATERAL (SELECT e.actor_user_id FROM app_lm_person_consent_event e
                                   WHERE e.consent_id = c.id AND e.action = 'RECORDED'
                                   ORDER BY e.occurred_at DESC LIMIT 1) recording ON c.answered_via = 'BY_HAND'
                LEFT JOIN app_lm_user recorder ON recorder.id = recording.actor_user_id
                WHERE c.workspace_id = :workspaceId
                  AND (CAST(:projectId AS uuid) IS NULL OR c.project_id = :projectId)
                ORDER BY p.full_name, p.id, c.purpose, pr.position_title
                LIMIT :limit
                """, parameters, (row, index) -> {
            String via = row.getString("answered_via");
            String channel = row.getString("answered_channel");
            return new ConsentRegisterRow(row.getObject("person_id", UUID.class), row.getString("person_name"),
                    ConsentPurpose.valueOf(row.getString("purpose")), row.getString("position_title"),
                    row.getBoolean("client_named"), ConsentStatus.valueOf(row.getString("status")),
                    instantOf(row, "requested_at"), row.getString("requested_by_name"), instantOf(row, "answered_at"),
                    via == null ? null : ConsentAnsweredVia.valueOf(via), instantOf(row, "valid_until"),
                    row.getString("wording_version"), row.getString("wording"),
                    channel == null ? null : ConsentChannel.valueOf(channel), row.getBoolean("evidence_document"),
                    row.getBoolean("evidence_words"), row.getBoolean("evidence_note"), row.getInt("evidence_files"),
                    row.getString("recorded_by_name"), row.getString("notice_version"));
        });
    }

    /** Everyone whose objection to contact stands (B16), at most {@code limit}; a position narrows it to whom it maps. */
    List<ObjectionRegisterRow> objectionsOf(UUID workspaceId, UUID projectId, int limit) {
        MapSqlParameterSource parameters = new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("projectId", projectId)
                .addValue("limit", limit);
        return jdbc.query("""
                SELECT p.id, p.full_name, p.do_not_contact_source, p.do_not_contact_set_at,
                       u.full_name AS recorded_by_name
                FROM app_lm_person p
                LEFT JOIN app_lm_user u ON u.id = p.do_not_contact_set_by
                WHERE p.workspace_id = :workspaceId
                  AND p.do_not_contact
                  AND p.do_not_contact_source IS NOT NULL
                  AND (CAST(:projectId AS uuid) IS NULL OR EXISTS (
                      SELECT 1 FROM app_lm_project_candidate pc
                      WHERE pc.person_id = p.id AND pc.project_id = :projectId))
                ORDER BY p.full_name, p.id
                LIMIT :limit
                """, parameters, (row, index) -> new ObjectionRegisterRow(row.getObject("id", UUID.class),
                row.getString("full_name"), ContactStopKind.valueOf(row.getString("do_not_contact_source")),
                instantOf(row, "do_not_contact_set_at"), row.getString("recorded_by_name")));
    }

    /** Every share-with-client consent on a position, whatever it stands at. */
    List<PersonConsent> sharesOn(UUID workspaceId, UUID projectId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM app_lm_person_consent WHERE workspace_id = :workspaceId"
                + " AND project_id = :projectId AND purpose = 'SHARE_WITH_CLIENT' ORDER BY created_at",
                new MapSqlParameterSource("workspaceId", workspaceId).addValue("projectId", projectId),
                this::consentOf);
    }

    /** Who is on a position: their person id to their candidate row there. */
    Map<UUID, UUID> candidatesOnPosition(UUID workspaceId, UUID projectId) {
        Map<UUID, UUID> byPerson = new LinkedHashMap<>();
        jdbc.query("SELECT person_id, id FROM app_lm_project_candidate"
                        + " WHERE workspace_id = :workspaceId AND project_id = :projectId",
                new MapSqlParameterSource("workspaceId", workspaceId).addValue("projectId", projectId),
                row -> {
                    byPerson.put(row.getObject("person_id", UUID.class), row.getObject("id", UUID.class));
                });
        return byPerson;
    }

    /**
     * Whether a consent, or an answer in its history, names the document as its only proof (before V280), or a
     * standing answer names it among its files.
     */
    boolean isEvidence(UUID documentId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM app_lm_person_consent WHERE evidence_document_id = :documentId)
                    OR EXISTS (SELECT 1 FROM app_lm_person_consent_event WHERE evidence_document_id = :documentId)
                    OR EXISTS (SELECT 1 FROM app_lm_person_consent c JOIN app_lm_person p ON p.id = c.person_id
                               WHERE c.evidence_document_ids @> ARRAY[CAST(:documentId AS uuid)]
                                 AND %s)
                """.formatted(STANDING_ANSWER), new MapSqlParameterSource("documentId", documentId), Boolean.class));
    }

    /**
     * The notes among these that prove an answer standing now (V280), each with that answer: the note a consent holds
     * today, so a later answer or a clearing frees the one before it.
     */
    Map<UUID, ConsentChoiceStanding> answersProvedBy(Collection<UUID> noteIds) {
        if (noteIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, ConsentChoiceStanding> proved = new LinkedHashMap<>();
        jdbc.query("""
                SELECT c.evidence_note_id AS note_id,
                       CASE WHEN bool_or(c.purpose = 'KEEP_ON_FILE' AND c.status = 'GIVEN') THEN 'ALL_ROLES'
                            WHEN bool_or(c.status = 'GIVEN') THEN 'THIS_ROLE'
                            ELSE 'DECLINED' END AS answer
                FROM app_lm_person_consent c
                JOIN app_lm_person p ON p.id = c.person_id
                WHERE c.evidence_note_id IN (:noteIds) AND %s
                GROUP BY c.evidence_note_id
                """.formatted(STANDING_ANSWER), new MapSqlParameterSource("noteIds", noteIds), row -> {
            proved.put(row.getObject("note_id", UUID.class), ConsentChoiceStanding.valueOf(row.getString("answer")));
        });
        return proved;
    }

    /** Which of these are the person's own consent evidence files: the ids are the client's to send. */
    Set<UUID> consentEvidenceAmong(UUID workspaceId, UUID personId, Collection<UUID> documentIds) {
        if (documentIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.queryForList("""
                SELECT id FROM app_lm_person_document
                WHERE workspace_id = :workspaceId AND person_id = :personId AND id IN (:documentIds)
                  AND category = 'CONSENT_EVIDENCE'
                """, new MapSqlParameterSource("workspaceId", workspaceId).addValue("personId", personId)
                .addValue("documentIds", documentIds), UUID.class));
    }

    /** The people on a position whose objection to contact stands (B16), with when it was set. */
    Map<UUID, Instant> objectionsOnPosition(UUID workspaceId, UUID projectId) {
        Map<UUID, Instant> byPerson = new LinkedHashMap<>();
        jdbc.query("""
                SELECT p.id, p.do_not_contact_set_at FROM app_lm_person p
                JOIN app_lm_project_candidate pc ON pc.person_id = p.id
                WHERE pc.workspace_id = :workspaceId AND pc.project_id = :projectId
                  AND p.do_not_contact_source IS NOT NULL
                """, new MapSqlParameterSource("workspaceId", workspaceId).addValue("projectId", projectId),
                row -> {
                    byPerson.put(row.getObject("id", UUID.class), instantOf(row, "do_not_contact_set_at"));
                });
        return byPerson;
    }

    /** When a position was archived (#1475); null while it is open. */
    Instant archivedAtOf(UUID projectId) {
        return jdbc.query("SELECT archived_at FROM app_lm_project WHERE id = :projectId",
                        new MapSqlParameterSource("projectId", projectId), (row, index) -> instantOf(row, "archived_at"))
                .stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    boolean isPersonsDocument(UUID workspaceId, UUID personId, UUID documentId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM app_lm_person_document
                               WHERE id = :documentId AND person_id = :personId AND workspace_id = :workspaceId)
                """, new MapSqlParameterSource("documentId", documentId).addValue("personId", personId)
                .addValue("workspaceId", workspaceId), Boolean.class));
    }

    List<PersonConsent> askedOnLink(UUID linkId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM app_lm_person_consent WHERE request_link_id = :linkId"
                + " ORDER BY purpose", new MapSqlParameterSource("linkId", linkId), this::consentOf);
    }

    /**
     * Whether the request on the link was the daily scan's renewal (V280): the one request nobody sends, so its page
     * offers to renew or to let the consent end.
     */
    boolean isRenewal(UUID consentId, UUID linkId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM app_lm_person_consent_event
                               WHERE consent_id = :consentId AND link_id = :linkId AND action = 'REQUESTED'
                                 AND via = 'SYSTEM')
                """, new MapSqlParameterSource("consentId", consentId).addValue("linkId", linkId), Boolean.class));
    }

    /** The answers the history records on the link, by consent: what a reopened request page says was answered. */
    Map<UUID, ConsentStatus> answersOnLink(UUID linkId) {
        Map<UUID, ConsentStatus> byConsent = new LinkedHashMap<>();
        jdbc.query("""
                SELECT consent_id, status FROM app_lm_person_consent_event
                WHERE link_id = :linkId AND action = 'ANSWERED' ORDER BY occurred_at
                """, new MapSqlParameterSource("linkId", linkId), row -> {
                    byConsent.put(row.getObject("consent_id", UUID.class),
                            ConsentStatus.valueOf(row.getString("status")));
                });
        return byConsent;
    }

    /**
     * Opens a request on the purpose: a row nobody asked about yet is made, any other reopened as asked — except a
     * given consent, which stays given while its renewal waits. The request's words and terms wait beside the answer
     * already given, never over it, until an answer copies them across. Answers what to put back if the email is
     * refused.
     */
    ConsentPriorState openRequest(UUID workspaceId, UUID personId, ConsentPurpose purpose, UUID projectId,
                                  UUID requestedBy, UUID linkId, Instant now, Instant expiresAt, boolean clientNamed,
                                  String wordingVersion, String wording, Integer months) {
        MapSqlParameterSource parameters = new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("personId", personId)
                .addValue("purpose", purpose.name())
                .addValue("projectId", projectId)
                .addValue("requestedBy", requestedBy)
                .addValue("linkId", linkId)
                .addValue("now", Timestamp.from(now))
                .addValue("expiresAt", Timestamp.from(expiresAt))
                .addValue("clientNamed", clientNamed)
                .addValue("wordingVersion", wordingVersion)
                .addValue("wording", wording)
                .addValue("months", months);
        Optional<PersonConsent> held = jdbc.query("SELECT " + COLUMNS + " FROM app_lm_person_consent"
                        + " WHERE person_id = :personId AND purpose = :purpose"
                        + " AND project_id IS NOT DISTINCT FROM :projectId FOR UPDATE", parameters, this::consentOf)
                .stream().findFirst();
        ConsentPriorState prior;
        UUID consentId;
        ConsentStatus status;
        if (held.isEmpty()) {
            consentId = UUID.randomUUID();
            status = ConsentStatus.REQUESTED;
            jdbc.update("""
                    INSERT INTO app_lm_person_consent (id, workspace_id, person_id, purpose, project_id, status,
                        requested_at, requested_by, request_link_id, request_expires_at, request_client_named,
                        request_wording_version, request_wording, request_months)
                    VALUES (:id, :workspaceId, :personId, :purpose, :projectId, 'REQUESTED', :now, :requestedBy,
                            :linkId, :expiresAt, :clientNamed, :wordingVersion, :wording, :months)
                    """, parameters.addValue("id", consentId));
            prior = new ConsentPriorState(consentId, true, null, null, null, null, null, null, null, false, null);
        } else {
            PersonConsent consent = held.get();
            consentId = consent.id();
            status = consent.status() == ConsentStatus.GIVEN ? ConsentStatus.GIVEN : ConsentStatus.REQUESTED;
            jdbc.update("""
                    UPDATE app_lm_person_consent SET status = :status, requested_at = :now, requested_by = :requestedBy,
                        request_link_id = :linkId, request_expires_at = :expiresAt,
                        request_client_named = :clientNamed, request_wording_version = :wordingVersion,
                        request_wording = :wording, request_months = :months
                    WHERE id = :id
                    """, parameters.addValue("id", consentId).addValue("status", status.name()));
            prior = new ConsentPriorState(consentId, false, consent.status(), consent.requestedAt(),
                    consent.requestedBy(), consent.requestLinkId(), consent.requestExpiresAt(),
                    consent.requestWordingVersion(), consent.requestWording(), consent.requestClientNamed(),
                    consent.requestMonths());
        }
        appendEvent(workspaceId, personId, consentId, ConsentEventAction.REQUESTED, status,
                requestedBy == null ? ConsentEventVia.SYSTEM : ConsentEventVia.STAFF, linkId, requestedBy,
                wordingVersion, wording, now);
        return prior;
    }

    /**
     * An answer on the page, while its request is still open: the words answered become the consent's own. False when
     * it was already answered or has closed.
     */
    boolean answer(UUID consentId, UUID linkId, ConsentStatus answer, Instant now, Instant validUntil,
                   String noticeVersion) {
        return jdbc.update("""
                UPDATE app_lm_person_consent SET status = :status, answered_at = :now, answered_via = 'PAGE',
                    valid_until = :validUntil, request_expires_at = NULL, wording = request_wording,
                    wording_version = request_wording_version, client_named = request_client_named,
                    answered_channel = 'PRIVACY_PAGE', evidence_document_id = NULL, evidence_text = NULL,
                    evidence_note_id = NULL, evidence_document_ids = '{}', notice_version = :noticeVersion
                WHERE id = :id AND request_link_id = :linkId AND request_expires_at > :now
                """, new MapSqlParameterSource("id", consentId)
                .addValue("linkId", linkId)
                .addValue("noticeVersion", noticeVersion)
                .addValue("status", answer.name())
                .addValue("now", Timestamp.from(now))
                .addValue("validUntil", validUntil == null ? null : Timestamp.from(validUntil))) > 0;
    }

    /** A no to a renewal: the consent stands until its own date, under its own words, and only the request closes. */
    boolean closeRenewal(UUID consentId, UUID linkId, Instant now) {
        return jdbc.update("""
                UPDATE app_lm_person_consent SET request_expires_at = NULL
                WHERE id = :id AND request_link_id = :linkId AND request_expires_at > :now AND status = 'GIVEN'
                """, new MapSqlParameterSource("id", consentId)
                .addValue("linkId", linkId)
                .addValue("now", Timestamp.from(now))) > 0;
    }

    boolean withdraw(UUID consentId, UUID personId, Instant now, String noticeVersion) {
        return withdrawStanding(consentId, personId, now, noticeVersion, "PAGE", ConsentChannel.PRIVACY_PAGE);
    }

    /**
     * A yes their objection took back: from their page or an emailed stop link it is theirs, as a page answer is; one
     * a colleague recorded carries no channel, since only the objection was heard.
     */
    boolean withdrawOnObjection(UUID consentId, UUID personId, Instant now, String noticeVersion, boolean byTeam) {
        return byTeam ? withdrawStanding(consentId, personId, now, noticeVersion, "BY_HAND", null)
                : withdraw(consentId, personId, now, noticeVersion);
    }

    private boolean withdrawStanding(UUID consentId, UUID personId, Instant now, String noticeVersion,
                                     String answeredVia, ConsentChannel channel) {
        return jdbc.update("""
                UPDATE app_lm_person_consent SET status = 'WITHDRAWN', answered_at = :now, answered_via = :via,
                    valid_until = NULL, request_expires_at = NULL, answered_channel = :channel,
                    evidence_document_id = NULL, evidence_text = NULL, evidence_note_id = NULL,
                    evidence_document_ids = '{}', notice_version = :noticeVersion
                WHERE id = :id AND person_id = :personId AND status = 'GIVEN'
                """, new MapSqlParameterSource("id", consentId)
                .addValue("personId", personId)
                .addValue("noticeVersion", noticeVersion)
                .addValue("via", answeredVia)
                .addValue("channel", channel == null ? null : channel.name())
                .addValue("now", Timestamp.from(now))) > 0;
    }

    /**
     * An answer given another way, recorded by a colleague; closes any request still open on the purpose. It clears
     * {@code requested_at} too: a day recorded by hand can fall before the request, and the renewal scan would then
     * never see the answer as newer than the asking.
     */
    UUID recordByHand(UUID workspaceId, UUID personId, ConsentPurpose purpose, UUID projectId, ConsentStatus answer,
                      Instant answeredAt, Instant validUntil, ConsentProof proof) {
        return jdbc.queryForObject("""
                INSERT INTO app_lm_person_consent (workspace_id, person_id, purpose, project_id, status, answered_at,
                                                   answered_via, valid_until, answered_channel, evidence_document_id,
                                                   evidence_text, notice_version, evidence_note_id,
                                                   evidence_document_ids)
                VALUES (:workspaceId, :personId, :purpose, :projectId, :status, :answeredAt, 'BY_HAND', :validUntil,
                        :channel, :evidenceDocumentId, :evidenceText, :noticeVersion, :evidenceNoteId,
                        CAST(:evidenceDocumentIds AS uuid[]))
                ON CONFLICT (person_id, purpose, project_id) DO UPDATE SET status = EXCLUDED.status,
                    answered_at = EXCLUDED.answered_at, answered_via = 'BY_HAND', valid_until = EXCLUDED.valid_until,
                    request_expires_at = NULL, requested_at = NULL, answered_channel = EXCLUDED.answered_channel,
                    evidence_document_id = EXCLUDED.evidence_document_id, evidence_text = EXCLUDED.evidence_text,
                    notice_version = EXCLUDED.notice_version, evidence_note_id = EXCLUDED.evidence_note_id,
                    evidence_document_ids = EXCLUDED.evidence_document_ids
                RETURNING id
                """, new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("channel", proof.channel() == null ? null : proof.channel().name())
                .addValue("evidenceDocumentId", proof.evidenceDocumentId())
                .addValue("evidenceText", proof.evidenceText())
                .addValue("noticeVersion", proof.noticeVersion())
                .addValue("evidenceNoteId", proof.evidenceNoteId())
                .addValue("evidenceDocumentIds", proof.evidenceDocumentIdsLiteral())
                .addValue("personId", personId)
                .addValue("purpose", purpose.name())
                .addValue("projectId", projectId)
                .addValue("status", answer.name())
                .addValue("answeredAt", Timestamp.from(answeredAt))
                .addValue("validUntil", validUntil == null ? null : Timestamp.from(validUntil)), UUID.class);
    }

    /**
     * A refused request undone: the row it made is deleted, any other put back as it stood — but only while the row is
     * still that request's. The send runs after the commit, so an answer recorded by hand or a newer request may have
     * landed since, and stands.
     */
    void restore(ConsentPriorState prior, UUID refusedLinkId, Instant refusedRequestedAt) {
        MapSqlParameterSource parameters = new MapSqlParameterSource("id", prior.consentId())
                .addValue("refusedLinkId", refusedLinkId)
                .addValue("refusedRequestedAt", Timestamp.from(refusedRequestedAt));
        String stillThatRequest = " AND request_link_id = :refusedLinkId AND requested_at = :refusedRequestedAt";
        if (prior.created()) {
            jdbc.update("DELETE FROM app_lm_person_consent WHERE id = :id" + stillThatRequest, parameters);
            return;
        }
        jdbc.update("""
                UPDATE app_lm_person_consent SET status = :status, requested_at = :requestedAt,
                    requested_by = :requestedBy, request_link_id = :linkId, request_expires_at = :expiresAt,
                    request_wording_version = :wordingVersion, request_wording = :wording,
                    request_client_named = :clientNamed, request_months = :months
                WHERE id = :id""" + stillThatRequest, parameters.addValue("status", prior.status().name())
                .addValue("requestedAt", timestampOf(prior.requestedAt()))
                .addValue("requestedBy", prior.requestedBy())
                .addValue("linkId", prior.requestLinkId())
                .addValue("expiresAt", timestampOf(prior.requestExpiresAt()))
                .addValue("wordingVersion", prior.requestWordingVersion())
                .addValue("wording", prior.requestWording())
                .addValue("clientNamed", prior.requestClientNamed())
                .addValue("months", prior.requestMonths()));
    }

    /**
     * Requests past their date close: an unanswered one becomes expired, an unanswered renewal leaves the consent as
     * given. A cleared answer (V280) was never given and holds no request, so it is never touched. Answers every row it
     * closed.
     */
    List<PersonConsent> closeLapsedRequests(UUID workspaceId, Instant now, int limit) {
        return jdbc.query("""
                UPDATE app_lm_person_consent
                   SET status = CASE WHEN status = 'REQUESTED' THEN 'EXPIRED' ELSE status END,
                       request_expires_at = NULL
                 WHERE id IN (SELECT id FROM app_lm_person_consent
                               WHERE workspace_id = :workspaceId AND request_expires_at <= :now
                                 AND status <> 'CLEARED'
                               ORDER BY request_expires_at LIMIT :limit FOR UPDATE SKIP LOCKED)
                RETURNING""" + " " + COLUMNS, new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("now", Timestamp.from(now))
                .addValue("limit", limit), this::consentOf);
    }

    List<PersonConsent> expireLapsedConsents(UUID workspaceId, Instant now, int limit) {
        return jdbc.query("""
                UPDATE app_lm_person_consent SET status = 'EXPIRED'
                 WHERE id IN (SELECT id FROM app_lm_person_consent
                               WHERE workspace_id = :workspaceId AND status = 'GIVEN' AND valid_until <= :now
                               ORDER BY valid_until LIMIT :limit FOR UPDATE SKIP LOCKED)
                RETURNING""" + " " + COLUMNS, new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("now", Timestamp.from(now))
                .addValue("limit", limit), this::consentOf);
    }

    /**
     * Keep-on-file consents ending within the window whose holder has not been asked since giving them, a page at a
     * time after {@code after} (null for the first page), so the people no email may reach never hold back the rest.
     */
    List<PersonConsent> dueRenewal(UUID workspaceId, Instant now, Instant windowEnd, PersonConsent after, int limit) {
        return jdbc.query("SELECT " + COLUMNS + """
                 FROM app_lm_person_consent
                 WHERE workspace_id = :workspaceId AND purpose = 'KEEP_ON_FILE' AND status = 'GIVEN'
                   AND valid_until > :now AND valid_until <= :windowEnd AND request_expires_at IS NULL
                   AND (requested_at IS NULL OR requested_at < answered_at)
                   AND (CAST(:afterUntil AS timestamptz) IS NULL
                        OR (valid_until, id) > (CAST(:afterUntil AS timestamptz), CAST(:afterId AS uuid)))
                 ORDER BY valid_until, id LIMIT :limit
                """, new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("now", Timestamp.from(now))
                .addValue("windowEnd", Timestamp.from(windowEnd))
                .addValue("afterUntil", after == null ? null : Timestamp.from(after.validUntil()))
                .addValue("afterId", after == null ? null : after.id())
                .addValue("limit", limit), this::consentOf);
    }

    void appendEvent(UUID workspaceId, UUID personId, UUID consentId, ConsentEventAction action, ConsentStatus status,
                     ConsentEventVia via, UUID linkId, UUID actorUserId, String wordingVersion, String wording,
                     Instant at) {
        appendEvent(workspaceId, personId, consentId, action, status, via, linkId, actorUserId, wordingVersion, wording,
                at, ConsentProof.NONE);
    }

    void appendEvent(UUID workspaceId, UUID personId, UUID consentId, ConsentEventAction action, ConsentStatus status,
                     ConsentEventVia via, UUID linkId, UUID actorUserId, String wordingVersion, String wording,
                     Instant at, ConsentProof proof) {
        jdbc.update("""
                INSERT INTO app_lm_person_consent_event (workspace_id, person_id, consent_id, action, status, via,
                    link_id, actor_user_id, wording_version, wording, occurred_at, channel, evidence_document_id,
                    evidence_text, notice_version, evidence_note_id, evidence_document_ids)
                VALUES (:workspaceId, :personId, :consentId, :action, :status, :via, :linkId, :actor, :wordingVersion,
                        :wording, :at, :channel, :evidenceDocumentId, :evidenceText, :noticeVersion, :evidenceNoteId,
                        CAST(:evidenceDocumentIds AS uuid[]))
                """, new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("channel", proof.channel() == null ? null : proof.channel().name())
                .addValue("evidenceDocumentId", proof.evidenceDocumentId())
                .addValue("evidenceText", proof.evidenceText())
                .addValue("noticeVersion", proof.noticeVersion())
                .addValue("evidenceNoteId", proof.evidenceNoteId())
                .addValue("evidenceDocumentIds", proof.evidenceDocumentIdsLiteral())
                .addValue("personId", personId)
                .addValue("consentId", consentId)
                .addValue("action", action.name())
                .addValue("status", status.name())
                .addValue("via", via.name())
                .addValue("linkId", linkId)
                .addValue("actor", actorUserId)
                .addValue("wordingVersion", wordingVersion)
                .addValue("wording", wording)
                .addValue("at", Timestamp.from(at)));
    }

    private PersonConsent consentOf(ResultSet row, int index) throws SQLException {
        String via = row.getString("answered_via");
        return new PersonConsent(row.getObject("id", UUID.class), row.getObject("person_id", UUID.class),
                ConsentPurpose.valueOf(row.getString("purpose")), row.getObject("project_id", UUID.class),
                ConsentStatus.valueOf(row.getString("status")), instantOf(row, "requested_at"),
                row.getObject("requested_by", UUID.class), row.getObject("request_link_id", UUID.class),
                instantOf(row, "request_expires_at"), instantOf(row, "answered_at"),
                via == null ? null : ConsentAnsweredVia.valueOf(via), instantOf(row, "valid_until"),
                row.getBoolean("client_named"), row.getString("wording_version"), row.getString("wording"),
                row.getString("request_wording_version"), row.getString("request_wording"),
                row.getBoolean("request_client_named"), row.getObject("request_months", Integer.class),
                row.getString("answered_channel") == null ? null
                        : ConsentChannel.valueOf(row.getString("answered_channel")),
                row.getObject("evidence_document_id", UUID.class), row.getString("evidence_text"),
                row.getString("notice_version"), row.getObject("evidence_note_id", UUID.class),
                uuidsOf(row, "evidence_document_ids"));
    }

    private static List<UUID> uuidsOf(ResultSet row, String column) throws SQLException {
        Array array = row.getArray(column);
        if (array == null) {
            return List.of();
        }
        return Arrays.stream((Object[]) array.getArray()).map(value -> UUID.fromString(value.toString())).toList();
    }

    private static Instant instantOf(ResultSet row, String column) throws SQLException {
        Timestamp value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Timestamp timestampOf(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }
}
