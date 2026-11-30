package app.lightmove.api.migration.service;

import app.lightmove.api.core.audit.constant.PlatformEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.dataimport.constant.ImportTargetField;
import app.lightmove.api.dataimport.model.HeaderMatch;
import app.lightmove.api.dataimport.service.HeuristicColumnMatcher;
import app.lightmove.api.migration.constant.BundleState;
import app.lightmove.api.migration.constant.FieldTarget;
import app.lightmove.api.migration.constant.MappingKind;
import app.lightmove.api.migration.constant.TagTarget;
import app.lightmove.api.migration.constant.UserTarget;
import app.lightmove.api.migration.dto.DecideMappingRequest;
import app.lightmove.api.migration.dto.MappingMemberOption;
import app.lightmove.api.migration.dto.MappingReasonOption;
import app.lightmove.api.migration.dto.MappingRowResponse;
import app.lightmove.api.migration.dto.MappingStageOption;
import app.lightmove.api.migration.dto.MappingStatusOption;
import app.lightmove.api.migration.dto.MigrationMappingResponse;
import app.lightmove.api.migration.model.FirmCatalogue;
import app.lightmove.api.migration.model.FirmStatus;
import app.lightmove.api.migration.model.Migration;
import app.lightmove.api.migration.model.MigrationMapping;
import app.lightmove.api.migration.model.SourceValueCount;
import app.lightmove.api.migration.model.StagedSource;
import app.lightmove.api.migration.model.StagedTag;
import app.lightmove.api.migration.model.StagedUser;
import app.lightmove.api.migration.repository.MigrationMappingRepository;
import app.lightmove.api.migration.repository.StagedRecordRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * The Map step (docs/migration-console.md): every source status, user, tag and person field a checked bundle staged,
 * proposed an answer from the firm's own catalogue, then the operator's. A source user's address is read from staging
 * to match a member and to show beside them, and is never written anywhere.
 */
@Service
@RequiredArgsConstructor
public class MigrationMappingService {

    static final int FIELD_KEYS = 200;
    static final int SAMPLES = 3;
    /** As long as {@code app_lm_migration_mapping.source_key} keeps. */
    static final int MAX_SOURCE_KEY = 300;

    private static final Map<ImportTargetField, FieldTarget> FIELD_MATCHES = Map.of(
            ImportTargetField.CANDIDATE_TITLE, FieldTarget.TITLE,
            ImportTargetField.COMPANY_NAME, FieldTarget.COMPANY,
            ImportTargetField.CANDIDATE_EMAIL, FieldTarget.EMAIL,
            ImportTargetField.CANDIDATE_PHONE, FieldTarget.PHONE,
            ImportTargetField.CANDIDATE_LINKEDIN, FieldTarget.LINKEDIN,
            ImportTargetField.CANDIDATE_CITY, FieldTarget.LOCATION,
            ImportTargetField.CANDIDATE_COUNTRY, FieldTarget.LOCATION,
            ImportTargetField.CANDIDATE_SUMMARY, FieldTarget.SUMMARY);

    private final MigrationService migrations;
    private final MigrationMappingRepository mappings;
    private final StagedRecordRepository staged;
    private final FirmMappingCatalogue catalogue;
    private final HeuristicColumnMatcher matcher;
    private final AuditService audit;

    public MigrationMappingResponse view(UUID migrationId) {
        Migration migration = requireChecked(migrationId);
        FirmCatalogue firm = catalogue.of(migration.firmWorkspaceId());
        StagedSource source = read(migration, true);
        proposeWhatChanged(migrationId, source, firm);
        return responseOf(source, firm, held(migrationId));
    }

    /** @throws ApiException {@code MIGRATION_MAPPING_INVALID} for a source value the bundle lacks or a choice the firm does not offer */
    public MigrationMappingResponse decide(UUID operatorId, UUID migrationId, DecideMappingRequest request,
                                           HttpServletRequest httpRequest) {
        Migration migration = requireChecked(migrationId);
        FirmCatalogue firm = catalogue.of(migration.firmWorkspaceId());
        StagedSource source = read(migration, false);
        String detail = blankToNull(request.targetDetail());
        if (!sourceKeysOf(source, request.kind()).contains(request.sourceKey())
                || !isOffered(request.kind(), request.target(), detail, firm)) {
            throw ApiException.of(ErrorCode.MIGRATION_MAPPING_INVALID);
        }
        proposeWhatChanged(migrationId, source, firm);
        mappings.decide(migrationId, request.kind(), request.sourceKey(), request.target(), detail, operatorId);
        audit.event(PlatformEventType.MIGRATION_MAPPING_CHANGED)
                .actor(operatorId)
                .target("migration", migrationId)
                .detail("kind", request.kind().name())
                .detail("sourceKey", request.sourceKey())
                .detail("target", request.target())
                .detailIfPresent("targetDetail", detail)
                .from(httpRequest)
                .record();
        return responseOf(source, firm, held(migrationId));
    }

    private Migration requireChecked(UUID migrationId) {
        Migration migration = migrations.require(migrationId);
        if (migration.bundleState() != BundleState.PASSED) {
            throw ApiException.of(ErrorCode.MIGRATION_NOT_CHECKED);
        }
        return migration;
    }

    /**
     * Samples are read for the page only: a choice is answered without them, as reading every person's fields again for
     * one select would be the slowest thing the step does.
     */
    private StagedSource read(Migration migration, boolean withSamples) {
        UUID firm = migration.firmWorkspaceId();
        UUID id = migration.id();
        return WorkspaceScope.call(firm, () -> {
            List<SourceValueCount> keys = staged.personExtraKeys(firm, id, MAX_SOURCE_KEY);
            Map<String, List<String>> samples = new LinkedHashMap<>();
            if (withSamples) {
                staged.personExtraSamples(firm, id, SAMPLES).forEach((key, values) ->
                        samples.put(key, values.stream().map(SampleValues::shortened).toList()));
            }
            Map<String, Long> peopleByTag = staged.personTaggings(firm, id);
            // A tag given to no person waits for its home (companies, positions: Phase 6) and has nothing to map.
            List<StagedTag> personTags = staged.tags(firm, id).stream()
                    .filter(tag -> peopleByTag.getOrDefault(tag.sourceId(), 0L) > 0)
                    .toList();
            return new StagedSource(staged.candidacyStatuses(firm, id), staged.users(firm, id),
                    staged.countsBy(firm, id, "note", "author_id"), staged.countsBy(firm, id, "task", "assignee_id"),
                    personTags, peopleByTag, keys.stream().limit(FIELD_KEYS).toList(),
                    Math.max(0, keys.size() - FIELD_KEYS), samples);
        });
    }

    /** Only what is new, or a proposal the firm's catalogue now answers otherwise: an operator's answer stays. */
    private void proposeWhatChanged(UUID migrationId, StagedSource source, FirmCatalogue firm) {
        Map<String, MigrationMapping> held = held(migrationId);
        List<MigrationMapping> changed = proposals(source, firm).stream()
                .filter(proposal -> {
                    MigrationMapping current = held.get(key(proposal.kind(), proposal.sourceKey()));
                    return current == null || (current.decidedAt() == null
                            && !(Objects.equals(current.target(), proposal.target())
                                    && Objects.equals(current.targetDetail(), proposal.targetDetail())));
                })
                .toList();
        mappings.propose(migrationId, changed);
    }

    private List<MigrationMapping> proposals(StagedSource source, FirmCatalogue firm) {
        List<MigrationMapping> proposals = new ArrayList<>();
        for (SourceValueCount status : source.statuses()) {
            Optional<FirmStatus> same = firm.statusLabelled(status.value());
            proposals.add(MigrationMapping.proposed(MappingKind.STAGE, status.value(),
                    same.map(FirmStatus::key).orElse(null), null));
        }
        for (StagedUser user : source.users()) {
            proposals.add(user.email() == null ? formerColleague(user)
                    : firm.memberWithEmail(user.email())
                            .map(member -> MigrationMapping.proposed(MappingKind.USER, user.sourceId(),
                                    UserTarget.MEMBER.name(), member.userId().toString()))
                            .orElseGet(() -> formerColleague(user)));
        }
        for (StagedTag tag : source.tags()) {
            proposals.add(firm.tagLabelled(tag.name())
                    .map(label -> MigrationMapping.proposed(MappingKind.TAG, tag.sourceId(), TagTarget.EXISTING.name(),
                            label))
                    .orElseGet(() -> MigrationMapping.proposed(MappingKind.TAG, tag.sourceId(), TagTarget.NEW.name(),
                            null)));
        }
        for (SourceValueCount field : source.fields()) {
            FieldTarget target = matcher.match(field.value())
                    .filter(HeaderMatch::certain)
                    .map(match -> FIELD_MATCHES.get(match.field()))
                    .orElse(FieldTarget.KEEP);
            proposals.add(MigrationMapping.proposed(MappingKind.FIELD, field.value(),
                    (target == null ? FieldTarget.KEEP : target).name(), null));
        }
        return proposals;
    }

    private static MigrationMapping formerColleague(StagedUser user) {
        return MigrationMapping.proposed(MappingKind.USER, user.sourceId(), UserTarget.FORMER_COLLEAGUE.name(), null);
    }

    private static boolean isOffered(MappingKind kind, String target, @Nullable String detail, FirmCatalogue firm) {
        return switch (kind) {
            case STAGE -> firm.status(target)
                    .filter(status -> detail == null || status.offers(detail))
                    .isPresent();
            case USER -> switch (enumOf(UserTarget.class, target)) {
                case MEMBER -> detail != null && uuidOf(detail).flatMap(firm::member).isPresent();
                case FORMER_COLLEAGUE, UNNAMED -> detail == null;
                case null -> false;
            };
            case TAG -> switch (enumOf(TagTarget.class, target)) {
                case EXISTING -> detail != null && firm.tagLabelled(detail).isPresent();
                case NEW, SKIP -> detail == null;
                case null -> false;
            };
            case FIELD -> enumOf(FieldTarget.class, target) != null && detail == null;
        };
    }

    /** A row the dry run waits on: an unanswered status or user, or one the firm no longer offers. */
    private static boolean isLeft(MappingKind kind, @Nullable MigrationMapping held, FirmCatalogue firm) {
        if (held == null || held.target() == null) {
            return kind == MappingKind.STAGE || kind == MappingKind.USER;
        }
        if (!isOffered(kind, held.target(), held.targetDetail(), firm)) {
            return true;
        }
        return kind == MappingKind.STAGE && held.targetDetail() == null
                && firm.status(held.target()).map(FirmStatus::offersReasons).orElse(true);
    }

    private MigrationMappingResponse responseOf(StagedSource source, FirmCatalogue firm,
                                                Map<String, MigrationMapping> held) {
        List<MappingRowResponse> fields = source.fields().stream()
                .map(field -> row(MappingKind.FIELD, field.value(), field.value(), field.count(), 0, null,
                        source.fieldSamples().getOrDefault(field.value(), List.of()), false, held, firm))
                .toList();
        List<MappingRowResponse> stages = source.statuses().stream()
                .map(status -> row(MappingKind.STAGE, status.value(), status.value(), status.count(), 0, null,
                        List.of(), false, held, firm))
                .toList();
        List<MappingRowResponse> people = source.users().stream()
                .map(user -> {
                    MigrationMapping answer = held.get(key(MappingKind.USER, user.sourceId()));
                    boolean matched = answer != null && UserTarget.MEMBER.name().equals(answer.target())
                            && user.email() != null && answer.targetDetail() != null
                            && uuidOf(answer.targetDetail()).flatMap(firm::member)
                                    .filter(member -> member.email().equalsIgnoreCase(user.email().strip()))
                                    .isPresent();
                    return row(MappingKind.USER, user.sourceId(), user.name(),
                            source.notesByAuthor().getOrDefault(user.sourceId(), 0L),
                            source.tasksByAssignee().getOrDefault(user.sourceId(), 0L), user.email(), List.of(),
                            matched, held, firm);
                })
                .toList();
        List<MappingRowResponse> tags = source.tags().stream()
                .map(tag -> row(MappingKind.TAG, tag.sourceId(), tag.name(),
                        source.peopleByTag().getOrDefault(tag.sourceId(), 0L), 0, null, List.of(), false, held, firm))
                .toList();
        int total = fields.size() + stages.size() + people.size() + tags.size();
        int left = (int) Stream.of(fields, stages, people, tags)
                .flatMap(List::stream)
                .filter(MappingRowResponse::left)
                .count();
        return new MigrationMappingResponse(fields, stages, people, tags, stageOptionsOf(firm),
                firm.members().stream().map(member -> new MappingMemberOption(member.userId(), member.name())).toList(),
                firm.tags(), source.fieldsNotShown(), total - left, total, left);
    }

    private static MappingRowResponse row(MappingKind kind, String sourceKey, String label, long count,
                                          long secondCount, @Nullable String email, List<String> samples,
                                          boolean matchedByEmail, Map<String, MigrationMapping> held,
                                          FirmCatalogue firm) {
        MigrationMapping answer = held.get(key(kind, sourceKey));
        return new MappingRowResponse(sourceKey, label, count, secondCount, email, samples,
                answer == null ? null : answer.target(), answer == null ? null : answer.targetDetail(),
                matchedByEmail, isLeft(kind, answer, firm), answer == null ? null : answer.decidedByName(),
                answer == null ? null : answer.decidedAt());
    }

    private static List<MappingStageOption> stageOptionsOf(FirmCatalogue firm) {
        Map<String, List<FirmStatus>> byStage = firm.statuses().stream()
                .collect(Collectors.groupingBy(FirmStatus::stageKey, LinkedHashMap::new, Collectors.toList()));
        return byStage.values().stream()
                .map(statuses -> new MappingStageOption(statuses.getFirst().stageKey(), statuses.getFirst().stageLabel(),
                        statuses.stream()
                                .map(status -> new MappingStatusOption(status.key(), status.label(),
                                        status.outOfProcess(), status.reasons().stream()
                                                .map(reason -> new MappingReasonOption(reason.key(), reason.label()))
                                                .toList()))
                                .toList()))
                .toList();
    }

    private Map<String, MigrationMapping> held(UUID migrationId) {
        return mappings.findAll(migrationId).stream()
                .collect(Collectors.toMap(mapping -> key(mapping.kind(), mapping.sourceKey()), Function.identity()));
    }

    private static List<String> sourceKeysOf(StagedSource source, MappingKind kind) {
        return switch (kind) {
            case STAGE -> source.statuses().stream().map(SourceValueCount::value).toList();
            case USER -> source.users().stream().map(StagedUser::sourceId).toList();
            case TAG -> source.tags().stream().map(StagedTag::sourceId).toList();
            case FIELD -> source.fields().stream().map(SourceValueCount::value).toList();
        };
    }

    private static String key(MappingKind kind, String sourceKey) {
        return kind + "\u0000" + sourceKey;
    }

    private static <E extends Enum<E>> @Nullable E enumOf(Class<E> type, String name) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    private static Optional<UUID> uuidOf(String value) {
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException notAnId) {
            return Optional.empty();
        }
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
