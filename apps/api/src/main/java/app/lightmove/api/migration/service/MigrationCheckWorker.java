package app.lightmove.api.migration.service;

import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.config.MigrationSettings;
import app.lightmove.api.migration.repository.MigrationRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Checks uploaded bundles, one at a time on each instance. Migrations are console data, so the claim needs no
 * workspace; staging opens the firm's. A check taken three times without finishing is given up as failed, and the
 * operator uploads the file again.
 */
@Component
@RequiredArgsConstructor
public class MigrationCheckWorker {

    static final int MAX_ATTEMPTS = 3;

    private final MigrationRepository migrations;
    private final MigrationBundleCheck check;
    private final LightMoveProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${lightmove.migration.check-tick}",
            initialDelayString = "${lightmove.migration.check-tick}")
    public void checkNext() {
        MigrationSettings settings = properties.migration();
        Instant staleBefore = clock.instant().minus(settings.checkStaleAfter());
        migrations.giveUpStaleChecks(staleBefore, MAX_ATTEMPTS);
        Optional<UUID> claimed = migrations.claimCheck(staleBefore, MAX_ATTEMPTS);
        claimed.ifPresent(check::check);
    }
}
