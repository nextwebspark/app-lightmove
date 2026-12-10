package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.model.ErasedPerson;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** An erasure answers every open privacy request of the person's: nothing of theirs is left to copy or correct. */
@Component
@RequiredArgsConstructor
class PersonErasurePrivacyRequests implements PersonErasureContributor {

    private final PrivacyRequestService privacyRequests;

    @Override
    public void erase(ErasedPerson person) {
        privacyRequests.answeredByErasure(person.workspaceId(), person.erasedBy(), person.personId());
    }
}
