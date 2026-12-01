package app.lightmove.api.core.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import app.lightmove.api.core.concurrent.service.ThreadContextPropagation;
import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.core.migration.model.ImportedWrite;
import app.lightmove.api.core.migration.service.ImportContext;
import app.lightmove.api.core.persistence.model.ImportAwareCreationTimestampGeneration;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class ImportContextTest {

    private static final Instant SOURCE_TIME = Instant.parse("2019-03-04T10:15:00Z");

    @Test
    @DisplayName("outside an import a write is stamped now and nothing is quiet")
    void outsideAnImportIsNow() {
        assertThat(ImportContext.isQuiet()).isFalse();
        assertThat(ImportContext.current()).isEmpty();
        assertThat(ImportContext.writeTime()).isCloseTo(Instant.now(), within(5, ChronoUnit.SECONDS));
    }

    @Test
    @DisplayName("inside an import a write takes the source's time, quietly, and the outer state comes back after")
    void insideAnImportTakesTheSourceTime() {
        ImportContext.run(new ImportedWrite(SourceSystem.BULLHORN, SOURCE_TIME), () -> {
            assertThat(ImportContext.isQuiet()).isTrue();
            assertThat(ImportContext.writeTime()).isEqualTo(SOURCE_TIME);
            ImportContext.run(ImportedWrite.asOfNow(SourceSystem.BULLHORN),
                    () -> assertThat(ImportContext.writeTime()).isCloseTo(Instant.now(), within(5, ChronoUnit.SECONDS)));
            assertThat(ImportContext.writeTime()).isEqualTo(SOURCE_TIME);
        });
        assertThat(ImportContext.isQuiet()).isFalse();
    }

    @Test
    @DisplayName("a failing write still leaves the thread outside the import")
    void aFailureRestoresTheThread() {
        assertThatThrownBy(() -> ImportContext.run(new ImportedWrite(SourceSystem.INVENIAS, SOURCE_TIME), () -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(ImportContext.isQuiet()).isFalse();
    }

    @Test
    @DisplayName("work handed to another thread stays quiet and keeps the source's time")
    void handedOffWorkStaysInTheImport() {
        AtomicReference<Instant> seen = new AtomicReference<>();
        AtomicReference<Boolean> quiet = new AtomicReference<>();
        ImportContext.run(new ImportedWrite(SourceSystem.CLOCKWORK, SOURCE_TIME), () ->
                CompletableFuture.runAsync(ThreadContextPropagation.wrap(() -> {
                    seen.set(ImportContext.writeTime());
                    quiet.set(ImportContext.isQuiet());
                })).join());
        assertThat(seen.get()).isEqualTo(SOURCE_TIME);
        assertThat(quiet.get()).isTrue();
    }

    @Test
    @DisplayName("a source time in the future is refused, beyond the skew two clocks may disagree by")
    void aFutureTimeIsRefused() {
        assertThatThrownBy(() -> new ImportedWrite(SourceSystem.EZEKIA, Instant.now().plus(Duration.ofDays(1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new ImportedWrite(SourceSystem.EZEKIA, Instant.now().plus(ImportedWrite.CLOCK_SKEW).minusSeconds(5))
                .occurredAt()).isNotNull();
    }

    @Test
    @DisplayName("work handed over from outside an import runs outside the import the executing thread holds")
    void handedOverWorkNeverInheritsTheExecutingThreadsImport() {
        AtomicReference<Boolean> quiet = new AtomicReference<>();
        Runnable submittedOutside = ThreadContextPropagation.wrap(() -> quiet.set(ImportContext.isQuiet()));
        ImportContext.run(new ImportedWrite(SourceSystem.BULLHORN, SOURCE_TIME), () -> {
            submittedOutside.run();
            assertThat(ImportContext.isImporting()).as("the executing thread's own import comes back").isTrue();
        });
        assertThat(quiet.get()).isFalse();
    }

    @Test
    @DisplayName("an import is refused inside a transaction it could not outlast")
    void anImportOpensBeforeItsTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThatThrownBy(() -> ImportContext.run(ImportedWrite.asOfNow(SourceSystem.SPREADSHEET), () -> { }))
                    .isInstanceOf(IllegalStateException.class);
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    @DisplayName("a write is stamped to the microsecond Postgres keeps")
    void writeTimesAreMicroseconds() {
        Instant withNanos = Instant.parse("2019-03-04T10:15:00.123456789Z");
        ImportContext.run(new ImportedWrite(SourceSystem.THRIVE, withNanos), () -> assertThat(ImportContext.writeTime())
                .isEqualTo(Instant.parse("2019-03-04T10:15:00.123456Z")));
        assertThat(ImportContext.writeTime().getNano() % 1000).isZero();
    }

    @Test
    @DisplayName("an entity's creation stamp follows the import")
    void theCreationStampFollowsTheImport() {
        ImportAwareCreationTimestampGeneration generation = new ImportAwareCreationTimestampGeneration();
        assertThat((Instant) generation.generate(null, null, null, null)).isCloseTo(Instant.now(), within(5, ChronoUnit.SECONDS));
        ImportContext.run(new ImportedWrite(SourceSystem.THRIVE, SOURCE_TIME),
                () -> assertThat(generation.generate(null, null, null, null)).isEqualTo(SOURCE_TIME));
    }
}
