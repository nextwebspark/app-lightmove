package app.lightmove.api.platformwording.controller;

import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.PlatformAction;
import app.lightmove.api.core.security.rbac.RequirePlatformPermission;
import app.lightmove.api.core.security.rbac.RequireRecentTwoFactor;
import app.lightmove.api.platformwording.dto.PublishWordingRequest;
import app.lightmove.api.platformwording.dto.PutWordingLiveRequest;
import app.lightmove.api.platformwording.dto.SaveWordingDraftRequest;
import app.lightmove.api.platformwording.dto.WordingEntriesResponse;
import app.lightmove.api.platformwording.dto.WordingEntryResponse;
import app.lightmove.api.platformwording.dto.WordingHistoryLine;
import app.lightmove.api.platformwording.dto.WordingReleaseResponse;
import app.lightmove.api.platformwording.dto.WordingReleaseSummary;
import app.lightmove.api.platformwording.service.PlatformWordingService;
import app.lightmove.api.platformwording.service.WordingPublicationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The wording people read, for a platform super admin: read and draft under {@code WORDING_MANAGE}; a publish or a
 * move of the live release reaches every workspace, so each asks a fresh two-factor code. Nothing here reads inside a
 * workspace.
 */
@RestController
@RequestMapping("/api/v1/platform/wording")
@RequiredArgsConstructor
public class PlatformWordingController {

    private final PlatformWordingService wording;
    private final WordingPublicationService publication;

    @GetMapping("/entries")
    @RequirePlatformPermission(PlatformAction.WORDING_MANAGE)
    public WordingEntriesResponse entries() {
        return wording.entries();
    }

    @GetMapping("/entries/{key}/history")
    @RequirePlatformPermission(PlatformAction.WORDING_MANAGE)
    public List<WordingHistoryLine> history(@PathVariable String key) {
        return wording.history(key);
    }

    @PutMapping("/drafts/{key}")
    @RequirePlatformPermission(PlatformAction.WORDING_MANAGE)
    public WordingEntryResponse saveDraft(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable String key,
                                          @Valid @RequestBody SaveWordingDraftRequest request,
                                          HttpServletRequest httpRequest) {
        return wording.saveDraft(principal.userId(), key, request, httpRequest);
    }

    /** Answers the text as it now stands, or 204 for a text the catalogue no longer has. */
    @DeleteMapping("/drafts/{key}")
    @RequirePlatformPermission(PlatformAction.WORDING_MANAGE)
    public ResponseEntity<WordingEntryResponse> discardDraft(@AuthenticationPrincipal AuthPrincipal principal,
                                                             @PathVariable String key, HttpServletRequest httpRequest) {
        return wording.discardDraft(principal.userId(), key, httpRequest)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/releases")
    @RequirePlatformPermission(PlatformAction.WORDING_MANAGE)
    public List<WordingReleaseSummary> releases() {
        return wording.releases();
    }

    @GetMapping("/releases/{version}")
    @RequirePlatformPermission(PlatformAction.WORDING_MANAGE)
    public WordingReleaseResponse release(@PathVariable int version) {
        return wording.release(version);
    }

    @PostMapping("/releases")
    @ResponseStatus(HttpStatus.CREATED)
    @RequireRecentTwoFactor(PlatformAction.WORDING_PUBLISH)
    public WordingReleaseResponse publish(@AuthenticationPrincipal AuthPrincipal principal,
                                          @Valid @RequestBody PublishWordingRequest request,
                                          HttpServletRequest httpRequest) {
        return publication.publish(principal.userId(), request, httpRequest);
    }

    @PutMapping("/live")
    @RequireRecentTwoFactor(PlatformAction.WORDING_PUBLISH)
    public WordingReleaseResponse putLive(@AuthenticationPrincipal AuthPrincipal principal,
                                          @Valid @RequestBody PutWordingLiveRequest request,
                                          HttpServletRequest httpRequest) {
        return publication.putLive(principal.userId(), request, httpRequest);
    }
}
