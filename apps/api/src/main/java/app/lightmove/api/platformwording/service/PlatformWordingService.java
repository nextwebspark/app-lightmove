package app.lightmove.api.platformwording.service;

import app.lightmove.api.core.audit.constant.PlatformEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.wording.model.LiveWording;
import app.lightmove.api.core.wording.model.WordingEntry;
import app.lightmove.api.core.wording.model.WordingOverride;
import app.lightmove.api.core.wording.service.Wording;
import app.lightmove.api.core.wording.service.WordingCatalogue;
import app.lightmove.api.platformwording.constant.WordingStatus;
import app.lightmove.api.platformwording.dto.SaveWordingDraftRequest;
import app.lightmove.api.platformwording.dto.WordingDraftResponse;
import app.lightmove.api.platformwording.dto.WordingEntriesResponse;
import app.lightmove.api.platformwording.dto.WordingEntryResponse;
import app.lightmove.api.platformwording.dto.WordingHistoryLine;
import app.lightmove.api.platformwording.dto.WordingReleaseResponse;
import app.lightmove.api.platformwording.dto.WordingReleaseSummary;
import app.lightmove.api.platformwording.model.WordingDraft;
import app.lightmove.api.platformwording.model.WordingKeyChange;
import app.lightmove.api.platformwording.repository.PlatformWordingRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * The wording a super admin reads and drafts. A draft changes nothing anyone reads: only publishing does
 * ({@link WordingPublicationService}). A draft of the text that would serve anyway is refused, and one back to the
 * shipped text is stored as a reset.
 */
@Service
@RequiredArgsConstructor
public class PlatformWordingService {

    private final WordingCatalogue catalogue;
    private final Wording wording;
    private final PlatformWordingRepository repository;
    private final WordingTextRules rules;
    private final AuditService audit;

    public WordingEntriesResponse entries() {
        LiveWording live = wording.storedLive();
        Map<String, WordingDraft> drafts = repository.drafts().stream()
                .collect(Collectors.toMap(WordingDraft::key, Function.identity()));
        Map<String, WordingKeyChange> latest = repository.latestChangeByKey();
        List<WordingEntryResponse> entries = catalogue.entries().stream()
                .map(entry -> responseOf(entry, live, drafts.get(entry.key()), latest.get(entry.key())))
                .toList();
        return new WordingEntriesResponse(live.version(), entries);
    }

    public List<WordingHistoryLine> history(String key) {
        return repository.newestFirstChangesOf(require(key).key()).stream().map(WordingHistoryLine::of).toList();
    }

    public WordingEntryResponse saveDraft(UUID userId, String key, SaveWordingDraftRequest request,
                                          HttpServletRequest httpRequest) {
        WordingEntry entry = require(key);
        LiveWording live = wording.storedLive();
        WordingOverride published = live.overrides().get(entry.key());
        String withoutDraft = Wording.servingEditOf(entry, published).orElse(entry.shippedText());
        String edited = request.text() == null ? entry.shippedText() : rules.require(entry, request.text());
        if (edited.equals(withoutDraft) && (published == null || request.text() != null)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, WordingTextRules.FIELD,
                    "That is its wording now.");
        }
        String stored = edited.equals(entry.shippedText()) ? null : edited;
        String note = request.note() == null || request.note().isBlank() ? null : request.note().strip();
        repository.saveDraft(entry.key(), stored, entry.shippedSha256(), note, userId);
        audit.event(PlatformEventType.WORDING_DRAFT_SAVED)
                .actor(userId)
                .target("wording", entry.key())
                .detail("backToShipped", stored == null)
                .detailIfPresent("note", note)
                .from(httpRequest)
                .record();
        return entry(entry);
    }

    public WordingEntryResponse discardDraft(UUID userId, String key, HttpServletRequest httpRequest) {
        WordingEntry entry = require(key);
        if (!repository.removeDraft(entry.key())) {
            throw new ApiException(ErrorCode.NOT_FOUND, "No draft of wording " + entry.key());
        }
        audit.event(PlatformEventType.WORDING_DRAFT_DISCARDED)
                .actor(userId)
                .target("wording", entry.key())
                .from(httpRequest)
                .record();
        return entry(entry);
    }

    public List<WordingReleaseSummary> releases() {
        int live = repository.liveVersion();
        return repository.newestFirstReleases().stream().map(line -> WordingReleaseSummary.of(line, live)).toList();
    }

    public WordingReleaseResponse release(int version) {
        int live = repository.liveVersion();
        return repository.release(version)
                .map(release -> WordingReleaseResponse.of(release, live))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "No wording release " + version));
    }

    /** A key off the catalogue is answered as any unknown route is. */
    WordingEntry require(String key) {
        return catalogue.entry(key).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    private WordingEntryResponse entry(WordingEntry entry) {
        WordingDraft draft = repository.drafts().stream()
                .filter(candidate -> candidate.key().equals(entry.key()))
                .findFirst()
                .orElse(null);
        return responseOf(entry, wording.storedLive(), draft, repository.latestChangeByKey().get(entry.key()));
    }

    private static WordingEntryResponse responseOf(WordingEntry entry, LiveWording live, WordingDraft draft,
                                                   WordingKeyChange lastChange) {
        WordingOverride published = live.overrides().get(entry.key());
        String serving = Wording.servingEditOf(entry, published).orElse(null);
        WordingStatus status = published == null ? WordingStatus.SHIPPED
                : serving == null ? WordingStatus.EDIT_SET_ASIDE
                : published.shippedSha256().equals(entry.shippedSha256()) ? WordingStatus.EDITED
                : WordingStatus.SHIPPED_TEXT_CHANGED;
        WordingDraftResponse draftResponse = draft == null ? null
                : new WordingDraftResponse(draft.text(), draft.note(), draft.updatedBy(), draft.updatedAt(),
                        !draft.shippedSha256().equals(entry.shippedSha256()));
        return new WordingEntryResponse(entry.key(), entry.page(), entry.area(), entry.kind(), entry.surface(),
                entry.shippedText(), published == null ? null : published.text(),
                serving != null ? serving : entry.shippedText(), status, List.copyOf(entry.placeholders()),
                entry.maxLength(), draftResponse,
                lastChange == null ? null : lastChange.version(),
                lastChange == null ? null : lastChange.publishedBy(),
                lastChange == null ? null : lastChange.publishedAt());
    }
}
