package app.lightmove.api.core.migration.service;

import app.lightmove.api.core.migration.model.ImportedWrite;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Whether the running thread is writing a migrated record (docs/data-migration.md F2, F4). Inside one, a new row is
 * stamped with the source's time rather than now, and the write is quiet: {@code NotificationRules} writes no bell, so
 * no digest or mail follows, and {@code WebhookEventRecorder} records no event. Nothing else is gated; enrichment is
 * never set off by an import filing in the first place. {@code ThreadContextPropagation} carries it into
 * {@code @Async} work.
 */
public final class ImportContext {

    private static final ThreadLocal<@Nullable ImportedWrite> CURRENT = new ThreadLocal<>();

    private ImportContext() {
    }

    public static void run(ImportedWrite write, Runnable task) {
        call(write, () -> {
            task.run();
            return null;
        });
    }

    /**
     * Opened before the record's transaction, never inside one: the quiet must still hold when the transaction commits,
     * since webhook events are recorded before commit and bells are handed off at it. Entered inside a transaction, it
     * would close first and both would go out for every migrated row.
     */
    public static <T> T call(ImportedWrite write, Supplier<T> task) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("An import context must be opened before its transaction begins");
        }
        try {
            return callBound(write, task::get);
        } catch (RuntimeException | Error failed) {
            throw failed;
        } catch (Exception checked) {
            throw new IllegalStateException(checked);
        }
    }

    public static Optional<ImportedWrite> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** Whether the running write is a migrated one: the gate on import-only entry points. */
    public static boolean isImporting() {
        return CURRENT.get() != null;
    }

    /** Whether side effects a person's own write would set off are skipped. Today, exactly while importing. */
    public static boolean isQuiet() {
        return isImporting();
    }

    /**
     * When a row written now is said to have been written: the source's time inside an import, else now. To the
     * microsecond, which is what Postgres keeps, so the entity in hand matches the row a re-read returns.
     */
    public static Instant writeTime() {
        ImportedWrite write = CURRENT.get();
        Instant at = write != null && write.occurredAt() != null ? write.occurredAt() : Instant.now();
        return at.truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * Binds the submitter's import, or none, for the task and restores the thread's own after. Always bound, never
     * passed through: a task handed over from outside an import must not run inside one the executing thread holds.
     */
    public static Runnable propagating(Runnable task) {
        ImportedWrite submitted = CURRENT.get();
        return () -> {
            try {
                callBound(submitted, () -> {
                    task.run();
                    return null;
                });
            } catch (RuntimeException | Error failed) {
                throw failed;
            } catch (Exception checked) {
                throw new IllegalStateException(checked);
            }
        };
    }

    public static <T> Callable<T> propagating(Callable<T> task) {
        ImportedWrite submitted = CURRENT.get();
        return () -> callBound(submitted, task);
    }

    private static <T> T callBound(@Nullable ImportedWrite write, Callable<T> task) throws Exception {
        ImportedWrite previous = CURRENT.get();
        bind(write);
        try {
            return task.call();
        } finally {
            bind(previous);
        }
    }

    private static void bind(@Nullable ImportedWrite write) {
        if (write == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(write);
        }
    }
}
