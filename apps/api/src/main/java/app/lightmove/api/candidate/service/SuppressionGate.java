package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.SuppressionReason;
import app.lightmove.api.candidate.model.CandidateContact;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.SuppressionKey;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What every door asks the workspace's suppression list (#920): the add form, the plugin and a spreadsheet are
 * refused with {@code PERSON_SUPPRESSED}, while Find executives and People Search leave a suppressed person out
 * before anything is filed or fetched. Keys are normalised the way {@link PersonMatcher} reads a person.
 */
@Service
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class SuppressionGate {

    private final SuppressionEntries entries;

    /** Refuses a filing or an edit carrying a suppressed profile or address. */
    @Transactional(readOnly = true)
    public void refuseSuppressed(UUID workspaceId, String linkedinUrl, Collection<String> emails) {
        List<SuppressionKey> keys = new ArrayList<>();
        SuppressionKey profile = SuppressionKey.ofProfileUrlOrNull(linkedinUrl);
        if (profile != null) {
            keys.add(profile);
        }
        emails.stream().map(SuppressionKey::ofEmailOrNull).filter(Objects::nonNull).distinct().forEach(keys::add);
        if (!entries.entriesFor(workspaceId, keys).isEmpty()) {
            throw ApiException.of(ErrorCode.PERSON_SUPPRESSED);
        }
    }

    /**
     * Refuses mapping someone the workspace already knows whose own profile or any address they hold is listed.
     * A door's request may carry none of them — a name answered with an existing person, a capture matched by
     * profile to someone suppressed by email — so the person's keys are asked, not the request's.
     */
    @Transactional(readOnly = true)
    public void refuseSuppressedPerson(UUID workspaceId, Person person) {
        if (!suppressedPeopleOf(workspaceId, List.of(person)).isEmpty()) {
            throw ApiException.of(ErrorCode.PERSON_SUPPRESSED);
        }
    }

    /** The ids of those people whose own profile or any address they hold is listed — one query for any number. */
    @Transactional(readOnly = true)
    public Set<UUID> suppressedPeopleOf(UUID workspaceId, Collection<Person> people) {
        Map<SuppressionKey, Set<UUID>> peopleByKey = new HashMap<>();
        for (Person person : people) {
            for (SuppressionKey key : keysOf(person)) {
                peopleByKey.computeIfAbsent(key, held -> new HashSet<>()).add(person.getId());
            }
        }
        Set<UUID> suppressed = new HashSet<>();
        entries.entriesFor(workspaceId, peopleByKey.keySet()).keySet()
                .forEach(key -> suppressed.addAll(peopleByKey.get(key)));
        return suppressed;
    }

    /** Whether the list holds the person's profile or any address of theirs as an objection, not another reason. */
    @Transactional(readOnly = true)
    public boolean holdsObjectionOf(UUID workspaceId, Person person) {
        return entries.entriesFor(workspaceId, keysOf(person)).values().stream()
                .anyMatch(entry -> entry.getReason() == SuppressionReason.OBJECTED);
    }

    /** Per person, the ids of the objection entries holding their profile or any address — one query for any number. */
    @Transactional(readOnly = true)
    public Map<UUID, Set<UUID>> objectionEntriesOf(UUID workspaceId, Collection<Person> people) {
        Map<SuppressionKey, Set<UUID>> peopleByKey = new HashMap<>();
        for (Person person : people) {
            for (SuppressionKey key : keysOf(person)) {
                peopleByKey.computeIfAbsent(key, held -> new HashSet<>()).add(person.getId());
            }
        }
        Map<UUID, Set<UUID>> held = new HashMap<>();
        entries.entriesFor(workspaceId, peopleByKey.keySet()).forEach((key, entry) -> {
            if (entry.getReason() == SuppressionReason.OBJECTED) {
                peopleByKey.get(key).forEach(personId ->
                        held.computeIfAbsent(personId, none -> new HashSet<>()).add(entry.getId()));
            }
        });
        return held;
    }

    private static Set<SuppressionKey> keysOf(Person person) {
        Set<SuppressionKey> keys = new HashSet<>();
        SuppressionKey profile = SuppressionKey.ofProfileUrlOrNull(person.getLinkedinUrl());
        if (profile != null) {
            keys.add(profile);
        }
        for (CandidateContact email : person.emailContacts()) {
            SuppressionKey key = SuppressionKey.ofEmailOrNull(email.getValue());
            if (key != null) {
                keys.add(key);
            }
        }
        return keys;
    }

    /** Which of these addresses the list holds, as they were given — one query for any number. */
    @Transactional(readOnly = true)
    public Set<String> suppressedEmailsOf(UUID workspaceId, Collection<String> emails) {
        Map<SuppressionKey, Set<String>> spellingsByKey = new HashMap<>();
        for (String email : emails) {
            SuppressionKey key = SuppressionKey.ofEmailOrNull(email);
            if (key != null) {
                spellingsByKey.computeIfAbsent(key, held -> new HashSet<>()).add(email);
            }
        }
        Set<String> suppressed = new HashSet<>();
        entries.entriesFor(workspaceId, spellingsByKey.keySet()).keySet()
                .forEach(key -> suppressed.addAll(spellingsByKey.get(key)));
        return suppressed;
    }

    /** Whether the list holds the member profile this address names; false for one naming none. */
    @Transactional(readOnly = true)
    public boolean holdsProfile(UUID workspaceId, String linkedinUrl) {
        SuppressionKey profile = SuppressionKey.ofProfileUrlOrNull(linkedinUrl);
        return profile != null && !entries.entriesFor(workspaceId, List.of(profile)).isEmpty();
    }

    /** Which of these profile slugs the list holds, in every spelling they were given — one query for a page. */
    @Transactional(readOnly = true)
    public Set<String> suppressedProfileSlugsOf(UUID workspaceId, Collection<String> slugs) {
        Map<SuppressionKey, Set<String>> spellingsByKey = slugs.stream()
                .filter(slug -> slug != null && !slug.isBlank())
                .collect(Collectors.groupingBy(SuppressionKey::ofProfileSlug, Collectors.toSet()));
        Set<String> suppressed = new HashSet<>();
        entries.entriesFor(workspaceId, spellingsByKey.keySet()).keySet()
                .forEach(key -> suppressed.addAll(spellingsByKey.get(key)));
        return suppressed;
    }
}
