package app.lightmove.api.migration.service;

import app.lightmove.api.core.concurrent.service.ClaimedJobDrainer;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.migration.model.CheckClaim;
import app.lightmove.api.migration.model.MigrationCheckQueued;
import app.lightmove.api.migration.repository.MigrationRepository;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Checks uploaded bundles on a thread of its own ({@link ClaimedJobDrainer}), one at a time on each instance: a check
 * reads up to 2 GB three times and takes minutes, which the scheduler's shared threads must never wait on. Migrations
 * are console data, so the claim needs no workspace; staging opens the firm's. A check taken three times without
 * finishing is given up as failed, and the operator uploads the file again.
 */
@Component
public class MigrationCheckWorker {

    static final int MAX_ATTEMPTS = 3;

    private final MigrationRepository migrations;
    private final LightMoveProperties properties;
    private final Clock clock;
    private final ClaimedJobDrainer<CheckClaim> drainer;

    MigrationCheckWorker(MigrationRepository migrations, MigrationBundleCheck check, LightMoveProperties properties,
                         Clock clock) {
        this.migrations = migrations;
        this.properties = properties;
        this.clock = clock;
        this.drainer = new ClaimedJobDrainer<>("migration-check", this::claimNext, check::check,
                () -> migrations.isCheckWaiting(staleBefore(), MAX_ATTEMPTS));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void queued(MigrationCheckQueued queued) {
        wake();
    }

    /** Hands the look for a waiting check to the worker's thread and returns: the scheduler's threads are shared. */
    @Scheduled(fixedDelayString = "${lightmove.migration.check-tick}",
            initialDelayString = "${lightmove.migration.check-tick}")
    public void wake() {
        drainer.wake();
    }

    /** No check is running here: what a test waits for. */
    public boolean isIdle() {
        return drainer.isIdle();
    }

    private Optional<CheckClaim> claimNext() {
        Instant staleBefore = staleBefore();
        migrations.giveUpStaleChecks(staleBefore, MAX_ATTEMPTS);
        return migrations.claimCheck(staleBefore, MAX_ATTEMPTS);
    }

    private Instant staleBefore() {
        return clock.instant().minus(properties.migration().checkStaleAfter());
    }

    @PreDestroy
    void stop() {
        drainer.stop();
    }
}
