package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.ErasedHolding;
import app.lightmove.api.candidate.dto.PersonErasureConfirmationResponse;
import app.lightmove.api.candidate.model.CandidatePrivacySettings;
import app.lightmove.api.candidate.model.DataRequest;
import app.lightmove.api.candidate.model.ErasureConfirmation;
import app.lightmove.api.core.storage.model.EmailImage;
import app.lightmove.api.core.storage.model.EncodedImage;
import app.lightmove.api.core.storage.service.EmailImageService;
import app.lightmove.api.workspace.service.FirmService;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * The letter confirming an erasure: what it names is gathered inside the erasure, and it is drawn once that has
 * committed, with the copy of the firm's logo email signatures keep, which may first be fetched. A logo that cannot be
 * read leaves the letter without one, since the person is already gone and the letter is the admin's only copy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PersonErasureLetters {

    private final CandidatePrivacySettingsService privacySettings;
    private final DataRequestNames names;
    private final PersonDataRequests dataRequests;
    private final FirmService firms;
    private final EmailImageService emailImages;

    ErasureConfirmation confirmationOf(UUID workspaceId, UUID userId, String personName, DataRequest request,
                                       Map<ErasedHolding, Long> holdings, boolean suppressed) {
        CandidatePrivacySettings firm = privacySettings.settingsOf(workspaceId);
        return new ErasureConfirmation(personName,
                Optional.ofNullable(firm.controllerName()).orElseGet(() -> names.workspaceNameOf(workspaceId)),
                firm.privacyContactEmail(), names.colleagueNameOf(userId), dataRequests.todayOf(workspaceId, userId),
                request, holdings, suppressed);
    }

    public PersonErasureConfirmationResponse letterFor(UUID workspaceId, ErasureConfirmation confirmation) {
        return PersonErasureLetter.of(confirmation, logoOf(workspaceId));
    }

    private Optional<EncodedImage> logoOf(UUID workspaceId) {
        try {
            return emailImages.logoOf(workspaceId, firms.brandOf(workspaceId).logoUrl()).map(this::encodedOf);
        } catch (RuntimeException failure) {
            log.warn("erasure letter drawn without the logo of workspace {}", workspaceId, failure);
            return Optional.empty();
        }
    }

    private EncodedImage encodedOf(EmailImage logo) {
        try (InputStream content = emailImages.open(logo)) {
            return new EncodedImage(content.readAllBytes(), logo.getContentType(), logo.getWidth(), logo.getHeight());
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read the workspace logo's copy", failure);
        }
    }
}
