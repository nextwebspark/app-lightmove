package app.lightmove.api.core.migration.service;

import app.lightmove.api.core.migration.model.ImportedWrite;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Whether the running thread is writing a migrated record (docs/data-migration.md F2, F4). Inside one, a new row is
 * stamped with the source's time rather than now, and the writes are quiet: no notification, webhook, enrichment or
 * mail follows from them. Open it around the record's transaction, so it still holds when that commits and its
 * after-commit listeners run; {@code ThreadContextPropagation} carries it into {@code @Async} work.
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

    public static <T> T call(ImportedWrite write, Supplier<T> task) {
        ImportedWrite previous = CURRENT.get();
        CURRENT.set(write);
        try {
            return task.get();
        } finally {
            restore(previous);
        }
    }

    public static Optional<ImportedWrite> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** Side effects a person's own write would set off are skipped for a migrated one. */
    public static boolean isQuiet() {
        return CURRENT.get() != null;
    }

    /** When a row written now is said to have been written: the source's time inside an import, else now. */
    public static Instant writeTime() {
        ImportedWrite write = CURRENT.get();
        return write != null && write.occurredAt() != null ? write.occurredAt() : Instant.now();
    }

    public static Runnable propagating(Runnable task) {
        ImportedWrite submitted = CURRENT.get();
        if (submitted == null) {
            return task;
        }
        return () -> run(submitted, task);
    }

    public static <T> Callable<T> propagating(Callable<T> task) {
        ImportedWrite submitted = CURRENT.get();
        if (submitted == null) {
            return task;
        }
        return () -> {
            ImportedWrite previous = CURRENT.get();
            CURRENT.set(submitted);
            try {
                return task.call();
            } finally {
                restore(previous);
            }
        };
    }

    private static void restore(@Nullable ImportedWrite previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }
}
