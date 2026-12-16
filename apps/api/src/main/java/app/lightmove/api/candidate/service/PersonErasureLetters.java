package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.ErasedHolding;
import app.lightmove.api.candidate.dto.PersonErasureConfirmationResponse;
import app.lightmove.api.candidate.model.CandidatePrivacySettings;
import app.lightmove.api.candidate.model.DataRequest;
import app.lightmove.api.candidate.model.ErasureConfirmation;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Gathers what the letter confirming an erasure names: the firm, its privacy contact, the admin and their day. */
@Component
@RequiredArgsConstructor
class PersonErasureLetters {

    private final CandidatePrivacySettingsService privacySettings;
    private final DataRequestNames names;
    private final PersonDataRequests dataRequests;

    PersonErasureConfirmationResponse letterFor(UUID workspaceId, UUID userId, String personName, DataRequest request,
                                                Map<ErasedHolding, Long> holdings, boolean suppressed) {
        CandidatePrivacySettings firm = privacySettings.settingsOf(workspaceId);
        return PersonErasureLetter.of(new ErasureConfirmation(personName,
                Optional.ofNullable(firm.controllerName()).orElseGet(() -> names.workspaceNameOf(workspaceId)),
                firm.privacyContactEmail(), names.colleagueNameOf(userId), dataRequests.todayOf(workspaceId, userId),
                request, holdings, suppressed));
    }
}
