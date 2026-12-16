package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.MCP;
import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.candidate.dto.PersonRecordResponse;
import app.lightmove.api.candidate.service.CandidatePoolService;
import app.lightmove.api.candidate.service.CandidateTagService;
import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.publicapi.dto.PublicPersonTags;
import app.lightmove.api.publicapi.dto.PublicTag;
import app.lightmove.api.publicapi.dto.PublicTags;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

/**
 * The talent pool's tags, through the services the Candidates page uses: the workspace's people are worked under
 * {@code CANDIDATE_POOL_MANAGE}, a workspace action, so a workspace key names the member it acts for.
 */
@Capabilities
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class PeopleCapabilities {

    public static final String TAGS_LIST = "people.tags.list";
    public static final String TAG = "people.tag";
    public static final String UNTAG = "people.untag";

    private final CandidateTagService tags;
    private final CandidatePoolService pool;

    @Capability(name = TAGS_LIST, scope = ApiKeyScope.PEOPLE_READ,
            workspaceAction = WorkspaceAction.CANDIDATE_POOL_MANAGE, risk = CapabilityRisk.READ,
            surfaces = {PUBLIC_API, MCP})
    public PublicTags tags(CapabilityCaller caller) {
        return new PublicTags(tags.catalog(caller.workspaceId()).stream().map(PublicTag::of).toList());
    }

    @Capability(name = TAG, scope = ApiKeyScope.PEOPLE_WRITE, workspaceAction = WorkspaceAction.CANDIDATE_POOL_MANAGE,
            risk = CapabilityRisk.ADDITIVE, surfaces = {PUBLIC_API, MCP})
    public PublicPersonTags tag(CapabilityCaller caller, UUID personId, UUID tagId,
                                @Nullable HttpServletRequest origin) {
        return tagsOf(pool.tag(caller.actorUserId(), caller.workspaceId(), personId, tagId, origin));
    }

    @Capability(name = UNTAG, scope = ApiKeyScope.PEOPLE_WRITE,
            workspaceAction = WorkspaceAction.CANDIDATE_POOL_MANAGE, risk = CapabilityRisk.UPDATE,
            surfaces = {PUBLIC_API, MCP})
    public PublicPersonTags untag(CapabilityCaller caller, UUID personId, UUID tagId,
                                  @Nullable HttpServletRequest origin) {
        return tagsOf(pool.untag(caller.actorUserId(), caller.workspaceId(), personId, tagId, origin));
    }

    private static PublicPersonTags tagsOf(PersonRecordResponse person) {
        return new PublicPersonTags(person.personId(), person.tagIds() == null ? List.of() : person.tagIds());
    }
}
