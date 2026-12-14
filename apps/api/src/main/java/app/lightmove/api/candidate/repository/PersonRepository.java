package app.lightmove.api.candidate.repository;

import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.PersonEmailKey;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * The workspace's people. Every finder carries the workspace id, taken from the caller's principal one
 * layer up: a person is tenant data, and a lookup that could answer across firms must not exist.
 */
public interface PersonRepository extends JpaRepository<Person, UUID> {

    Optional<Person> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    long countByWorkspaceId(UUID workspaceId);

    boolean existsByIdAndWorkspaceId(UUID id, UUID workspaceId);

    List<Person> findByWorkspaceIdAndIdIn(UUID workspaceId, Collection<UUID> ids);

    List<Person> findByWorkspaceIdAndDoNotContactSourceIsNotNull(UUID workspaceId);

    /** A person of the caller's workspace, or the 404 a stranger's id gets too. */
    default Person requireInWorkspace(UUID id, UUID workspaceId) {
        return findByIdAndWorkspaceId(id, workspaceId).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    /** The person the workspace holds a LinkedIn profile as — one at most, by V95's unique index. */
    Optional<Person> findByWorkspaceIdAndProfileSlug(UUID workspaceId, String profileSlug);

    /** The people holding one address, on the key the ledger dedupes by. */
    @Query("""
            select distinct p from Person p join p.contacts k
            where p.workspaceId = :workspaceId and k.channel = 'EMAIL' and k.valueKey = :emailKey
            """)
    List<Person> findByWorkspaceIdAndEmailKey(UUID workspaceId, String emailKey);

    /** Who holds each of these addresses, on the ledger's key. */
    @Query("""
            select distinct k.valueKey as emailKey, p.id as personId from Person p join p.contacts k
            where p.workspaceId = :workspaceId and k.channel = 'EMAIL' and k.valueKey in :emailKeys
            """)
    List<PersonEmailKey> findHoldersByWorkspaceIdAndEmailKeyIn(UUID workspaceId, Collection<String> emailKeys);

    /**
     * People of one name who sit, on any mandate, at one employer — the possible-duplicate check's soft key.
     * The mapping's snapshotted company name stands for the employer, as no column on the person does.
     */
    @Query("""
            select distinct c.person from Candidate c
            where c.person.workspaceId = :workspaceId
              and lower(c.person.fullName) = lower(:fullName)
              and lower(c.companyName) = lower(:employerName)
            """)
    List<Person> findNamedAtEmployer(UUID workspaceId, String fullName, String employerName);
}
