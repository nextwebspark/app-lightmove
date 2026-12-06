package app.lightmove.api.platformwording.service;

import app.lightmove.api.core.audit.constant.PlatformEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.reload.PlatformConfigReload;
import app.lightmove.api.core.wording.model.WordingEntry;
import app.lightmove.api.core.wording.model.WordingOverride;
import app.lightmove.api.core.wording.service.Wording;
import app.lightmove.api.core.wording.service.WordingCatalogue;
import app.lightmove.api.platformwording.dto.PublishWordingRequest;
import app.lightmove.api.platformwording.dto.PutWordingLiveRequest;
import app.lightmove.api.platformwording.dto.WordingReleaseResponse;
import app.lightmove.api.platformwording.model.WordingChange;
import app.lightmove.api.platformwording.model.WordingDraft;
import app.lightmove.api.platformwording.model.WordingRelease;
import app.lightmove.api.platformwording.repository.PlatformWordingRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The two acts that change what every reader gets: publishing the drafts as the next release, and moving the live
 * label to another release. Each, its record and the reload are one transaction, so no instance reloads before it
 * commits; a publish re-checks every draft against this release's catalogue first.
 */
@Service
@RequiredArgsConstructor
public class WordingPublicationService {

    private final WordingCatalogue catalogue;
    private final PlatformWordingRepository repository;
    private final WordingTextRules rules;
    private final PlatformConfigReload reload;
    private final TransactionTemplate transactions;
    private final AuditService audit;

    public WordingReleaseResponse publish(UUID userId, PublishWordingRequest request, HttpServletRequest httpRequest) {
        String note = request.note().strip();
        Published published = transactions.execute(status -> {
            repository.lock();
            List<WordingDraft> drafts = repository.drafts();
            if (drafts.isEmpty()) {
                throw ApiException.of(ErrorCode.WORDING_NOTHING_TO_PUBLISH);
            }
            requireCurrent(drafts);
            int live = repository.liveVersion();
            Map<String, WordingOverride> overrides = new TreeMap<>(repository.release(live)
                    .map(WordingRelease::overrides)
                    .orElse(Map.of()));
            List<WordingChange> changes = new ArrayList<>();
            for (WordingDraft draft : drafts) {
                WordingEntry entry = catalogue.entry(draft.key()).orElseThrow();
                String from = Wording.servingEditOf(entry, overrides.get(entry.key())).orElse(entry.shippedText());
                String to = draft.text() == null ? entry.shippedText() : rules.require(entry, draft.text());
                if (draft.text() == null) {
                    overrides.remove(entry.key());
                } else {
                    overrides.put(entry.key(), new WordingOverride(to, entry.shippedSha256()));
                }
                if (!from.equals(to)) {
                    changes.add(new WordingChange(entry.key(), from, to));
                }
            }
            if (changes.isEmpty()) {
                throw ApiException.of(ErrorCode.WORDING_NOTHING_TO_PUBLISH);
            }
            int version = repository.nextVersion();
            repository.insertRelease(version, overrides, changes, note, userId);
            repository.moveLive(live, version, userId, null);
            repository.removeDrafts(drafts.stream().map(WordingDraft::key).toList());
            reload.bump(Wording.SCOPE);
            return new Published(live, version, changes.stream().map(WordingChange::key).toList());
        });
        audit.event(PlatformEventType.WORDING_PUBLISHED)
                .actor(userId)
                .target("wordingRelease", Integer.toString(published.version()))
                .detail("fromVersion", published.from())
                .detail("keys", String.join(",", published.keys()))
                .detail("note", note)
                .from(httpRequest)
                .record();
        return releaseResponse(published.version());
    }

    public WordingReleaseResponse putLive(UUID userId, PutWordingLiveRequest request,
                                          HttpServletRequest httpRequest) {
        int version = request.version();
        String reason = request.reason().strip();
        int from = transactions.execute(status -> {
            repository.lock();
            int live = repository.liveVersion();
            if (live == version) {
                throw ApiException.of(ErrorCode.WORDING_ALREADY_LIVE);
            }
            if (repository.release(version).isEmpty()) {
                throw new ApiException(ErrorCode.NOT_FOUND, "No wording release " + version);
            }
            repository.moveLive(live, version, userId, reason);
            reload.bump(Wording.SCOPE);
            return live;
        });
        audit.event(version < from ? PlatformEventType.WORDING_ROLLED_BACK : PlatformEventType.WORDING_PUT_LIVE)
                .actor(userId)
                .target("wordingRelease", Integer.toString(version))
                .detail("fromVersion", from)
                .detail("reason", reason)
                .from(httpRequest)
                .record();
        return releaseResponse(version);
    }

    /**
     * A draft is published only against the shipped text it was written for: a release that changed that text since
     * may have changed what the draft should say.
     */
    private void requireCurrent(List<WordingDraft> drafts) {
        List<String> outdated = drafts.stream()
                .filter(draft -> catalogue.entry(draft.key())
                        .map(entry -> !entry.shippedSha256().equals(draft.shippedSha256()))
                        .orElse(true))
                .map(WordingDraft::key)
                .toList();
        if (!outdated.isEmpty()) {
            throw ApiException.withProperty(ErrorCode.WORDING_DRAFT_OUTDATED, "keys", outdated);
        }
    }

    private WordingReleaseResponse releaseResponse(int version) {
        int live = repository.liveVersion();
        return repository.release(version).map(release -> WordingReleaseResponse.of(release, live)).orElseThrow();
    }

    private record Published(int from, int version, List<String> keys) {
    }
}
