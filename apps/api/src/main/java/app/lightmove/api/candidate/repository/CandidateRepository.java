package app.lightmove.api.candidate.repository;

import app.lightmove.api.candidate.model.Candidate;
import app.lightmove.api.candidate.model.MappedProfile;
import app.lightmove.api.candidate.model.PersonPlacement;
import app.lightmove.api.candidate.model.CandidateAttribution;
import app.lightmove.api.candidate.model.CandidateCount;
import app.lightmove.api.candidate.model.CandidateStatusCount;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.core.text.model.SearchText;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/**
 * A mandate's mapped executives. Every finder carries the project id — an unscoped lookup on people the firm is
 * researching must not exist; the project is resolved against the caller's workspace one layer up.
 */
public interface CandidateRepository extends JpaRepository<Candidate, UUID>, JpaSpecificationExecutor<Candidate> {

    @Query("select c.id as candidateId, c.addedBy as addedBy from Candidate c where c.projectId = :projectId")
    List<CandidateAttribution> findAttributionByProjectId(UUID projectId);

    @Query("select c.id as candidateId, c.addedBy as addedBy from Candidate c "
            + "where c.projectId = :projectId and c.id in :ids")
    List<CandidateAttribution> findAttributionByProjectIdAndIdIn(UUID projectId, Collection<UUID> ids);

    /** A page of one mandate's rows with their people, for a read that needs only the person's own columns. */
    @Query("select c from Candidate c join fetch c.person where c.projectId = :projectId and c.id in :ids")
    List<Candidate> findWithPersonByProjectIdAndIdIn(UUID projectId, Collection<UUID> ids);

    long countByProjectId(UUID projectId);

    /** Named rows of one mandate. */
    List<Candidate> findByProjectIdAndIdIn(UUID projectId, Collection<UUID> ids);

    /** Everyone mapped at these of the mandate's companies, unpaged: outreach's ticked companies. */
    List<Candidate> findByProjectIdAndTriageCompanyIdIn(UUID projectId, Collection<UUID> triageCompanyIds);

    @Query("select c.triageCompanyId as triageCompanyId, count(c) as executives from Candidate c "
            + "where c.projectId = :projectId and c.triageCompanyId in :triageCompanyIds group by c.triageCompanyId")
    List<MappedExecutiveCount> countByTriageCompany(UUID projectId, Collection<UUID> triageCompanyIds);

    /** Everyone mapped at one company, on every stage: what removing it would take. */
    long countByProjectIdAndTriageCompanyId(UUID projectId, UUID triageCompanyId);

    /** The talent map's read: the whole mandate, with no search box above it to narrow. */
    Page<Candidate> findByProjectId(UUID projectId, Pageable pageable);

    /** {@link #findByProjectId} as a client seat reads it: nobody hidden from the client. */
    Page<Candidate> findByProjectIdAndShownToClientTrue(UUID projectId, Pageable pageable);

    /** The Pipeline page's read: the whole position, each row with its person, status and stage. */
    @Query("""
            select c from Candidate c join fetch c.person join fetch c.status s join fetch s.stage
            where c.projectId = :projectId
            """)
    List<Candidate> findPipelineOfProject(UUID projectId);

    @Query("select c.status.stage.id from Candidate c where c.id = :id and c.projectId = :projectId")
    Optional<UUID> findStageIdByIdAndProjectId(UUID id, UUID projectId);

    /**
     * One stage of a position, its rows locked until the transaction ends: two drags into the same stage
     * queue here, so the second reads the ranks the first wrote rather than landing on the same one.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Candidate c where c.projectId = :projectId and c.status.stage.id = :stageId")
    List<Candidate> lockStageOfProject(UUID projectId, UUID stageId);

    Optional<Candidate> findByIdAndProjectId(UUID id, UUID projectId);

    List<Candidate> findByProjectIdAndExitReasonIdIsNotNull(UUID projectId);

    Optional<Candidate> findByProjectIdAndPersonId(UUID projectId, UUID personId);

    default Candidate requireInProject(UUID id, UUID projectId) {
        return findByIdAndProjectId(id, projectId).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    /**
     * The projects list's "Candidates" number, for every mandate on the page at once so the list stays
     * one query rather than one per row. Grouped, so a mandate with nobody mapped is missing from the
     * result rather than zero. Everyone at an out-of-process status has left the running.
     */
    @Query("select c.projectId as projectId, count(c) as total "
            + "from Candidate c where c.projectId in :projectIds "
            + "and c.status.outOfProcess = false "
            + "and (:clientVisibleOnly = false or c.shownToClient = true) "
            + "group by c.projectId")
    List<CandidateCount> countStillInTheRunningByProjectIdIn(Collection<UUID> projectIds,
                                                             boolean clientVisibleOnly);

    /**
     * Engaged, of those still in process: the built-in Engaged status, and anyone at a stage from the one the
     * built-in Interested status sits under onwards — so a workspace's own later stages count without naming
     * them, and the number every position showed before the catalog is the number it shows now.
     * {@code interestedFrom} is that stage's position, the caller's one read of the catalog.
     */
    @Query("select c.projectId as projectId, count(c) as total "
            + "from Candidate c where c.projectId in :projectIds "
            + "and c.status.outOfProcess = false "
            + "and (c.status.systemKey = app.lightmove.api.candidate.constant.CandidateSystemStatus.ENGAGED "
            + "  or c.status.stage.position >= :interestedFrom) "
            + "and (:clientVisibleOnly = false or c.shownToClient = true) "
            + "group by c.projectId")
    List<CandidateCount> countEngagedByProjectIdIn(Collection<UUID> projectIds, int interestedFrom,
                                                   boolean clientVisibleOnly);

    /**
     * Reached out, by stage: anyone past the stage the built-in Identified status sits under, except the two
     * statuses that mean nobody approached them (off-limits, out of scope).
     */
    @Query("select c.projectId as projectId, count(c) as total "
            + "from Candidate c where c.projectId in :projectIds "
            + "and c.status.stage.position > :identifiedAt "
            + "and (c.status.systemKey is null or c.status.systemKey not in ("
            + "  app.lightmove.api.candidate.constant.CandidateSystemStatus.OFF_LIMITS, "
            + "  app.lightmove.api.candidate.constant.CandidateSystemStatus.OUT_OF_SCOPE)) "
            + "and (:clientVisibleOnly = false or c.shownToClient = true) "
            + "group by c.projectId")
    List<CandidateCount> countReachedOutByProjectIdIn(Collection<UUID> projectIds, int identifiedAt,
                                                      boolean clientVisibleOnly);

    @Query("select c.status.id as statusId, count(c) as total from Candidate c where c.projectId = :projectId "
            + "and (:clientVisibleOnly = false or c.shownToClient = true) "
            + "group by c.status.id")
    List<CandidateStatusCount> countByStatusOfProject(UUID projectId, boolean clientVisibleOnly);

    /** How many candidates, across the workspace's positions, hold each of these statuses. */
    @Query("select c.status.id as statusId, count(c) as total from Candidate c where c.status.id in :statusIds "
            + "group by c.status.id")
    List<CandidateStatusCount> countByStatusIdIn(Collection<UUID> statusIds);

    /** Everyone a mandate has mapped, ruled out or not — the side panel's "Executives mapped". */
    @Query("select c.projectId as projectId, count(c) as total "
            + "from Candidate c where c.projectId in :projectIds "
            + "and (:clientVisibleOnly = false or c.shownToClient = true) "
            + "group by c.projectId")
    List<CandidateCount> countEveryoneByProjectIdIn(Collection<UUID> projectIds, boolean clientVisibleOnly);

    /**
     * Per mandate, how many of its non-declined triaged companies have at least one executive mapped
     * at them. Native for the reason {@link #findTriageCompanyIdsRankedByExecutiveStatus} is: the
     * declined filter lives on {@code triagecompany}'s table, which this side may join but not reach
     * through an entity. The aliases are quoted because Postgres folds a bare one to lower case, and
     * the projection matches on {@code projectId}.
     */
    @Query(
            value = "select c.project_id as \"projectId\", count(distinct c.triage_company_id) as \"total\" "
                    + "from app_lm_project_candidate c "
                    + "join app_lm_project_triage_company t on t.id = c.triage_company_id "
                    + "where c.project_id in (:projectIds) and t.status <> :declinedStatus "
                    + "and (:clientVisibleOnly = false or c.shown_to_client) "
                    + "group by c.project_id",
            nativeQuery = true)
    List<CandidateCount> countMappedCompaniesByProjectIdIn(Collection<UUID> projectIds, String declinedStatus,
                                                          boolean clientVisibleOnly);

    /** The person behind one of the mandate's rows, without loading either — the photo endpoint's read. */
    @Query("select c.person.id from Candidate c where c.id = :id and c.projectId = :projectId")
    Optional<UUID> findPersonIdByIdAndProjectId(UUID id, UUID projectId);

    /** The mandate's row for a person, by id alone. */
    @Query("select c.id from Candidate c where c.projectId = :projectId and c.person.id = :personId")
    Optional<UUID> findIdByProjectIdAndPersonId(UUID projectId, UUID personId);

    @Query("select distinct c.projectId from Candidate c where c.person.id = :personId")
    List<UUID> findProjectIdsByPersonId(UUID personId);

    /** {@link #findPersonIdByIdAndProjectId} as a client seat reads it: nobody hidden from the client. */
    @Query("select c.person.id from Candidate c where c.id = :id and c.projectId = :projectId "
            + "and c.shownToClient = true")
    Optional<UUID> findShownToClientPersonIdByIdAndProjectId(UUID id, UUID projectId);

    /**
     * Duplicate guard for someone mapped at one of the mandate's companies (its partner below: at none). Carries the
     * project id so scope never depends on calling order; a list, not {@code Optional}, so two rows sharing a name stay a
     * 409 rather than a 500, and an edit can exclude its own row.
     */
    List<Candidate> findByProjectIdAndTriageCompanyIdAndPersonFullNameIgnoreCase(
            UUID projectId, UUID triageCompanyId, String fullName);

    /**
     * How an import recognises someone it has already mapped. Email first: it identifies a person
     * rather than describing them, and survives two exports spelling the name differently. Any of
     * the addresses the ledger holds for them counts, matched on the key the ledger dedupes by. A
     * list rather than {@code Optional} because nothing stops two rows carrying one address.
     */
    @Query("""
            select distinct c from Candidate c join c.person p join p.contacts k
            where c.projectId = :projectId and k.channel = 'EMAIL' and k.valueKey = :emailKey
            """)
    List<Candidate> findByProjectIdAndEmailKey(UUID projectId, String emailKey);

    List<Candidate> findByProjectIdAndTriageCompanyIdIsNullAndPersonFullNameIgnoreCase(
            UUID projectId, String fullName);

    /** Whether this mandate already holds the person — the one row per project-person V91 enforces. */
    boolean existsByProjectIdAndPersonId(UUID projectId, UUID personId);

    /** Whether a mandate other than this one maps the person. */
    boolean existsByPersonIdAndProjectIdNot(UUID personId, UUID projectId);

    /**
     * Every mandate mapping one person: the drawer's Positions. The one finder not keyed on a project,
     * so it is keyed on the person's workspace instead — still never a lookup across firms.
     */
    @Query("""
            select c from Candidate c
            where c.person.id = :personId and c.person.workspaceId = :workspaceId
            order by c.createdAt
            """)
    List<Candidate> findPositionsOfPerson(UUID workspaceId, UUID personId);

    /** {@link #findPositionsOfPerson} for a page of people at once, the person loaded with each row. */
    @Query("""
            select c from Candidate c join fetch c.person p join fetch c.status s join fetch s.stage
            where p.id in :personIds and p.workspaceId = :workspaceId
            order by c.createdAt
            """)
    List<Candidate> findPositionsOfPeople(UUID workspaceId, Collection<UUID> personIds);

    /**
     * Narrows the mandate's rows that might name one LinkedIn profile ({@code like}: one profile is written several
     * ways, decoded or percent-encoded; both patterns {@code LikePatterns}-escaped). It never decides — {@code john}
     * matches {@code /in/johnny} — so the caller settles identity on the slug.
     */
    @Query("select c from Candidate c where c.projectId = :projectId "
            + "and (c.person.profileSlug = :slug "
            + "or lower(c.person.linkedinUrl) like concat('%/in/', :slugPattern, '%') escape '\\' "
            + "or lower(c.person.linkedinUrl) like concat('%/in/', :encodedSlugPattern, '%') escape '\\')")
    List<Candidate> findByProjectIdAndProfileSlugLike(UUID projectId, String slug, String slugPattern,
                                                      String encodedSlugPattern);

    /** Every profile URL the mandate holds — a sourcing run's "already mapped" set, settled on the slug by the caller. */
    @Query("select c.person.linkedinUrl from Candidate c where c.projectId = :projectId and c.person.linkedinUrl is not null")
    List<String> findLinkedinUrlsByProjectId(UUID projectId);

    @Query("select new app.lightmove.api.candidate.model.PersonPlacement(c.person.id, c.projectId, c.id) "
            + "from Candidate c where c.projectId in :projectIds and c.person.id in :personIds")
    List<PersonPlacement> findPlacements(Collection<UUID> projectIds, Collection<UUID> personIds);

    @Query("select new app.lightmove.api.candidate.model.MappedProfile(c.id, c.person.linkedinUrl) from Candidate c "
            + "where c.projectId = :projectId and c.person.linkedinUrl is not null")
    List<MappedProfile> findMappedProfilesByProjectId(UUID projectId);

    /**
     * Ids of the mandate's triaged companies with a mapped executive whose name matches — the seam
     * behind {@code MappedExecutiveLookupAdapter}'s answer to {@code triagecompany}'s Executive-name
     * filter. Distinct, and {@code triageCompanyId is not null} rather than trusting the caller never
     * to pass one of this project's unmapped executives through: a company id set has no place for
     * {@code null} in it.
     */
    @Query("select distinct c.triageCompanyId from Candidate c "
            + "where c.projectId = :projectId and c.triageCompanyId is not null and c.triageStatus = :triageStatus "
            + "and (:clientVisibleOnly = false or c.shownToClient = true) "
            + "and lower(c.person.fullName) like lower(concat('%', cast(:executiveName as string), '%'))")
    Set<UUID> findTriageCompanyIdsByProjectIdAndFullNameContainingIgnoreCase(
            UUID projectId, TriageCompanyStatus triageStatus, String executiveName, boolean clientVisibleOnly);

    @Query("select distinct c.triageCompanyId from Candidate c "
            + "where c.projectId = :projectId and c.triageCompanyId is not null")
    Set<UUID> findTriageCompanyIdsByProjectId(UUID projectId);

    /**
     * The executive half of the mandate's one search rule: name, title, city, country or employer name, and — only
     * for {@code includeStaffContent}, a reader holding {@code WORK_EXECUTE} — the person's live notes this position
     * reads ({@code NoteViewpoint}: its own and the person-level ones, never another position's) and their tags.
     * {@code pattern} is {@code SearchText.likePattern}; the company half is {@code triagecompany}'s. A null
     * {@code triageStatus} (a stage's enum name) matches people listed at any stage.
     */
    @Query(value = "select c.id as \"id\", c.triage_company_id as \"triageCompanyId\" "
            + "from app_lm_project_candidate c join app_lm_person p on p.id = c.person_id "
            + "where c.project_id = :projectId and (:clientVisibleOnly = false or c.shown_to_client) "
            + "and (cast(:triageStatus as varchar) is null or c.triage_status = :triageStatus) and ("
            + "  lower(p.full_name) like :pattern escape '\\' "
            + "  or lower(coalesce(p.title, '')) like :pattern escape '\\' "
            + "  or lower(coalesce(p.location_city, '')) like :pattern escape '\\' "
            + "  or lower(coalesce(p.location_country, '')) like :pattern escape '\\' "
            + "  or lower(coalesce(c.company_name, '')) like :pattern escape '\\' "
            + "  or (:includeStaffContent and exists ("
            + "    select 1 from app_lm_person_note n where n.person_id = c.person_id and n.deleted_at is null "
            + "    and (n.project_id = c.project_id or n.project_id is null) "
            + "    and lower(n.body) like :pattern escape '\\')) "
            + "  or (:includeStaffContent and exists ("
            + "    select 1 from app_lm_person_tag pt join app_lm_workspace_candidate_tag tag on tag.id = pt.tag_id "
            + "    where pt.person_id = c.person_id and lower(tag.label) like :pattern escape '\\')))",
            nativeQuery = true)
    List<SearchMatchedCandidate> findSearchMatches(UUID projectId, String pattern, boolean includeStaffContent,
                                                   boolean clientVisibleOnly, String triageStatus);

    /** The one place an audience becomes what the search may read: notes and tags for staff alone. */
    default List<SearchMatchedCandidate> findSearchMatches(UUID projectId, TriageCompanyStatus stage, SearchText search,
                                                           ProjectAudience audience) {
        return findSearchMatches(projectId, search.likePattern(), audience == ProjectAudience.STAFF,
                audience.clientVisibleOnly(), stage == null ? null : stage.name());
    }

    /**
     * Ids of the mandate's triaged companies with a mapped executive at one of these status keys — the
     * seam behind {@code MappedExecutiveLookupAdapter}'s answer to {@code triagecompany}'s Status
     * column filter. A key names one status of the project's own workspace, which is the only kind of
     * status its rows can hold.
     */
    @Query("select distinct c.triageCompanyId from Candidate c "
            + "where c.projectId = :projectId and c.triageCompanyId is not null and c.status.statusKey in :statusKeys "
            + "and c.triageStatus = :triageStatus "
            + "and (:clientVisibleOnly = false or c.shownToClient = true)")
    Set<UUID> findTriageCompanyIdsByProjectIdAndStatusKeyIn(UUID projectId, TriageCompanyStatus triageStatus,
                                                           Collection<String> statusKeys, boolean clientVisibleOnly);

    /**
     * Companies sitting at another stage with someone of theirs moved to this one (#903): each is listed on this
     * stage too, under that person alone.
     */
    @Query(value = "select distinct c.triage_company_id from app_lm_project_candidate c "
            + "join app_lm_project_triage_company t on t.id = c.triage_company_id "
            + "where c.project_id = :projectId and c.triage_status = :triageStatus and t.status <> :triageStatus "
            + "and (:clientVisibleOnly = false or c.shown_to_client)", nativeQuery = true)
    Set<UUID> findTriageCompanyIdsWithExecutivesMovedTo(UUID projectId, String triageStatus,
                                                       boolean clientVisibleOnly);

    /** {@link #findTriageCompanyIdsWithExecutivesMovedTo}'s counts for every stage at once: the badges' read. */
    @Query(value = "select c.triage_status as \"triageStatus\", count(distinct c.triage_company_id) as \"companies\" "
            + "from app_lm_project_candidate c join app_lm_project_triage_company t on t.id = c.triage_company_id "
            + "where c.project_id = :projectId and t.status <> c.triage_status "
            + "and (:clientVisibleOnly = false or c.shown_to_client) group by c.triage_status", nativeQuery = true)
    List<MovedCompanyCount> countCompaniesWithExecutivesMovedByStage(UUID projectId, boolean clientVisibleOnly);

    /** Who a company's move carries by default: the people still standing where the company stood. */
    List<Candidate> findByProjectIdAndTriageCompanyIdAndTriageStatus(UUID projectId, UUID triageCompanyId,
                                                                     TriageCompanyStatus triageStatus);

    List<Candidate> findByProjectIdAndTriageCompanyIdAndIdIn(UUID projectId, UUID triageCompanyId,
                                                             Collection<UUID> ids);

    /**
     * Ranks a stage's companies by their best mapped executive (stage, then status position). Lives here since
     * {@code triagecompany} may not join {@code app_lm_project_candidate}; returns ids, never its entities.
     * {@code ascending} is the rank's sign (nulls stay last); {@code withinIds} is an array as {@code in ()} is not SQL;
     * {@code clientVisibleOnly} is on the join too. Native: {@code group by t.id} is Postgres's primary-key rule.
     */
    @Query(
            value = "select t.id from app_lm_project_triage_company t "
                    + "left join app_lm_project_candidate c on c.triage_company_id = t.id "
                    + "  and c.triage_status = :status and (:clientVisibleOnly = false or c.shown_to_client) "
                    + "left join app_lm_workspace_candidate_status cs on cs.id = c.status_id "
                    + "left join app_lm_workspace_candidate_stage cg on cg.id = cs.stage_id "
                    + "where t.project_id = :projectId and (t.status = :status or exists ("
                    + "  select 1 from app_lm_project_candidate s where s.triage_company_id = t.id "
                    + "  and s.triage_status = :status and (:clientVisibleOnly = false or s.shown_to_client))) "
                    + "and (:companyName is null or lower(t.company_name) like lower(concat('%', :companyName, '%'))) "
                    + "and (:executiveName is null or exists ("
                    + "  select 1 from app_lm_project_candidate x join app_lm_person xp on xp.id = x.person_id "
                    + "  where x.triage_company_id = t.id and x.triage_status = :status "
                    + "  and (:clientVisibleOnly = false or x.shown_to_client) "
                    + "  and lower(xp.full_name) like lower(concat('%', :executiveName, '%'))"
                    + ")) "
                    + "and (cast(:withinIds as uuid[]) is null or t.id = any(cast(:withinIds as uuid[]))) "
                    + "group by t.id "
                    + "order by (case when :ascending then 1 else -1 end) * min(cg.position * 1000 + cs.position) "
                    + "asc nulls last, t.created_at desc",
            countQuery = "select count(*) from app_lm_project_triage_company t "
                    + "where t.project_id = :projectId and (t.status = :status or exists ("
                    + "  select 1 from app_lm_project_candidate s where s.triage_company_id = t.id "
                    + "  and s.triage_status = :status and (:clientVisibleOnly = false or s.shown_to_client))) "
                    + "and (:companyName is null or lower(t.company_name) like lower(concat('%', :companyName, '%'))) "
                    + "and (:executiveName is null or exists ("
                    + "  select 1 from app_lm_project_candidate x join app_lm_person xp on xp.id = x.person_id "
                    + "  where x.triage_company_id = t.id and x.triage_status = :status "
                    + "  and (:clientVisibleOnly = false or x.shown_to_client) "
                    + "  and lower(xp.full_name) like lower(concat('%', :executiveName, '%'))"
                    + ")) "
                    + "and (cast(:withinIds as uuid[]) is null or t.id = any(cast(:withinIds as uuid[])))",
            nativeQuery = true)
    Page<UUID> findTriageCompanyIdsRankedByExecutiveStatus(
            UUID projectId, String status, String companyName, String executiveName, UUID[] withinIds,
            boolean ascending, boolean clientVisibleOnly, Pageable pageable);

    /** {@link #findTriageCompanyIdsRankedByExecutiveStatus} narrowed to companies with at least one
     *  mapped executive whose status is one of the ticked ones — its own method for the reason
     *  {@code TriageCompanyRepository}'s equivalent used to be: the caller only ever reaches this one
     *  with a non-empty {@code executiveStatuses}, so the {@code in} needs no null-guard the way the
     *  other two filters above do. */
    @Query(
            value = "select t.id from app_lm_project_triage_company t "
                    + "left join app_lm_project_candidate c on c.triage_company_id = t.id "
                    + "  and c.triage_status = :status and (:clientVisibleOnly = false or c.shown_to_client) "
                    + "left join app_lm_workspace_candidate_status cs on cs.id = c.status_id "
                    + "left join app_lm_workspace_candidate_stage cg on cg.id = cs.stage_id "
                    + "where t.project_id = :projectId and (t.status = :status or exists ("
                    + "  select 1 from app_lm_project_candidate s where s.triage_company_id = t.id "
                    + "  and s.triage_status = :status and (:clientVisibleOnly = false or s.shown_to_client))) "
                    + "and (:companyName is null or lower(t.company_name) like lower(concat('%', :companyName, '%'))) "
                    + "and (:executiveName is null or exists ("
                    + "  select 1 from app_lm_project_candidate x join app_lm_person xp on xp.id = x.person_id "
                    + "  where x.triage_company_id = t.id and x.triage_status = :status "
                    + "  and (:clientVisibleOnly = false or x.shown_to_client) "
                    + "  and lower(xp.full_name) like lower(concat('%', :executiveName, '%'))"
                    + ")) "
                    + "and (cast(:withinIds as uuid[]) is null or t.id = any(cast(:withinIds as uuid[]))) "
                    + "and exists ("
                    + "  select 1 from app_lm_project_candidate y "
                    + "  join app_lm_workspace_candidate_status ys on ys.id = y.status_id "
                    + "  where y.triage_company_id = t.id and y.triage_status = :status and ys.key in (:executiveStatuses) "
                    + "  and (:clientVisibleOnly = false or y.shown_to_client)"
                    + ") "
                    + "group by t.id "
                    + "order by (case when :ascending then 1 else -1 end) * min(cg.position * 1000 + cs.position) "
                    + "asc nulls last, t.created_at desc",
            countQuery = "select count(*) from app_lm_project_triage_company t "
                    + "where t.project_id = :projectId and (t.status = :status or exists ("
                    + "  select 1 from app_lm_project_candidate s where s.triage_company_id = t.id "
                    + "  and s.triage_status = :status and (:clientVisibleOnly = false or s.shown_to_client))) "
                    + "and (:companyName is null or lower(t.company_name) like lower(concat('%', :companyName, '%'))) "
                    + "and (:executiveName is null or exists ("
                    + "  select 1 from app_lm_project_candidate x join app_lm_person xp on xp.id = x.person_id "
                    + "  where x.triage_company_id = t.id and x.triage_status = :status "
                    + "  and (:clientVisibleOnly = false or x.shown_to_client) "
                    + "  and lower(xp.full_name) like lower(concat('%', :executiveName, '%'))"
                    + ")) "
                    + "and (cast(:withinIds as uuid[]) is null or t.id = any(cast(:withinIds as uuid[]))) "
                    + "and exists ("
                    + "  select 1 from app_lm_project_candidate y "
                    + "  join app_lm_workspace_candidate_status ys on ys.id = y.status_id "
                    + "  where y.triage_company_id = t.id and y.triage_status = :status and ys.key in (:executiveStatuses) "
                    + "  and (:clientVisibleOnly = false or y.shown_to_client)"
                    + ")",
            nativeQuery = true)
    Page<UUID> findTriageCompanyIdsRankedByExecutiveStatusAndExecutiveStatuses(
            UUID projectId, String status, String companyName, String executiveName,
            List<String> executiveStatuses, UUID[] withinIds,
            boolean ascending, boolean clientVisibleOnly, Pageable pageable);
}
