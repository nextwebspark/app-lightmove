package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PrivacyLinkPurpose;
import app.lightmove.api.candidate.model.MintedStopLink;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.email.model.UnsubscribeLink;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The stop every email to a candidate carries (#924), whoever sends it: a link of its own per email, minted in the
 * transaction that records the send, which opens their page on "Stop emails from us?" and is also the one-click
 * {@code List-Unsubscribe} target. Using it is their objection ({@link PersonContactStop#optedOutByLink}), and it works
 * after its date too: only the page stops showing what is held.
 */
@Component
@RequiredArgsConstructor
class CandidateStopLinks {

    /** People unsubscribe from old mail. */
    static final Duration LIFETIME = Duration.ofDays(365);

    private final PrivacyLinkStore privacyLinks;
    private final LightMoveProperties properties;

    @Transactional(propagation = Propagation.MANDATORY)
    MintedStopLink mint(UUID workspaceId, UUID personId, UUID sentBy, Instant now) {
        return mintEach(workspaceId, List.of(personId), sentBy, now).get(personId);
    }

    /** One per person, in one batch; keyed by person id. */
    @Transactional(propagation = Propagation.MANDATORY)
    Map<UUID, MintedStopLink> mintEach(UUID workspaceId, Collection<UUID> personIds, UUID sentBy, Instant now) {
        String baseUrl = properties.web().baseUrl();
        Map<UUID, MintedStopLink> stops = new LinkedHashMap<>();
        privacyLinks.mintEach(workspaceId, personIds, PrivacyLinkPurpose.OPT_OUT, sentBy, now, LIFETIME)
                .forEach((personId, link) -> stops.put(personId, new MintedStopLink(baseUrl + "/privacy/"
                        + link.token(), new UnsubscribeLink(baseUrl + "/privacy/" + link.token() + "?action=opt-out",
                        baseUrl + "/api/v1/privacy/links/" + link.token() + "/opt-out"))));
        return stops;
    }
}
