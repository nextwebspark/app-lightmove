package app.lightmove.api.notification.model;

import app.lightmove.api.task.model.DueDigest;
import app.lightmove.api.task.model.DueDigestLine;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * A person's due tasks sorted into the digest's buckets, in their own working days: a task dated on a day off counts on
 * the next working day, it is late from the working day after that, and late work {@value #STALE_AFTER_DAYS}+ days old
 * is stale. Coming up runs to the end of the second working day ahead.
 */
public record DigestBuckets(LocalDate today, ZoneId zone, Set<DayOfWeek> workingDays, List<DueDigestLine> late,
                            List<DueDigestLine> fresh, List<DueDigestLine> stale, List<DueDigestLine> dueToday,
                            List<DueDigestLine> comingUp) {

    public static final int STALE_AFTER_DAYS = 14;
    public static final Set<DayOfWeek> MONDAY_TO_FRIDAY = Set.copyOf(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
    private static final int COMING_UP_WORKING_DAYS = 2;

    public DigestBuckets {
        workingDays = usableWeek(workingDays);
        late = List.copyOf(late);
        fresh = List.copyOf(fresh);
        stale = List.copyOf(stale);
        dueToday = List.copyOf(dueToday);
        comingUp = List.copyOf(comingUp);
    }

    public static DigestBuckets of(DueDigest due, ZoneId zone, Instant now) {
        return of(due, zone, now, MONDAY_TO_FRIDAY);
    }

    /** Lines in, soonest first; each bucket keeps that order. */
    public static DigestBuckets of(DueDigest due, ZoneId zone, Instant now, Set<DayOfWeek> workingDays) {
        Set<DayOfWeek> week = usableWeek(workingDays);
        LocalDate today = LocalDate.ofInstant(now, zone);
        List<DueDigestLine> late = due.lines().stream()
                .filter(line -> workingDayOf(line, zone, week).isBefore(today)).toList();
        return new DigestBuckets(today, zone, week, late,
                late.stream().filter(line -> daysLate(line, zone, week, today) < STALE_AFTER_DAYS).toList(),
                late.stream().filter(line -> daysLate(line, zone, week, today) >= STALE_AFTER_DAYS).toList(),
                due.lines().stream().filter(line -> workingDayOf(line, zone, week).equals(today)).toList(),
                due.lines().stream().filter(line -> workingDayOf(line, zone, week).isAfter(today)).toList());
    }

    public static Instant horizonOf(Instant now, ZoneId zone) {
        return horizonOf(now, zone, MONDAY_TO_FRIDAY);
    }

    /** How far ahead the task read must reach: the end of the last working day Coming up covers. */
    public static Instant horizonOf(Instant now, ZoneId zone, Set<DayOfWeek> workingDays) {
        Set<DayOfWeek> week = usableWeek(workingDays);
        LocalDate day = LocalDate.ofInstant(now, zone);
        int counted = 0;
        while (counted < COMING_UP_WORKING_DAYS) {
            day = day.plusDays(1);
            if (week.contains(day.getDayOfWeek())) {
                counted++;
            }
        }
        return day.plusDays(1).atStartOfDay(zone).toInstant();
    }

    /** A week with no working day would never end the walks above, so it reads as the common one. */
    public static Set<DayOfWeek> usableWeek(Set<DayOfWeek> workingDays) {
        return workingDays == null || workingDays.isEmpty() ? MONDAY_TO_FRIDAY : Set.copyOf(workingDays);
    }

    /** Only late, due-today or mentioned work sends a digest; Coming up alone does not. */
    public boolean hasNews(long unreadMentions) {
        return unreadMentions > 0 || !late.isEmpty() || !dueToday.isEmpty();
    }

    public long daysLate(DueDigestLine line) {
        return daysLate(line, zone, workingDays, today);
    }

    public boolean isDueToday(DueDigestLine line) {
        return workingDayOf(line, zone, workingDays).equals(today);
    }

    /** A task counted today though it was dated on a day off before: its time of day means nothing this morning. */
    public boolean isCarriedFromWeekend(DueDigestLine line) {
        return isDueToday(line) && !dayOf(line, zone).equals(today);
    }

    /** The working day a task is counted on. */
    public LocalDate workingDayOf(DueDigestLine line) {
        return workingDayOf(line, zone, workingDays);
    }

    public LocalDate dayOf(DueDigestLine line) {
        return dayOf(line, zone);
    }

    private static LocalDate dayOf(DueDigestLine line, ZoneId zone) {
        return LocalDate.ofInstant(line.dueAt(), zone);
    }

    private static LocalDate workingDayOf(DueDigestLine line, ZoneId zone, Set<DayOfWeek> workingDays) {
        LocalDate day = dayOf(line, zone);
        while (!workingDays.contains(day.getDayOfWeek())) {
            day = day.plusDays(1);
        }
        return day;
    }

    private static long daysLate(DueDigestLine line, ZoneId zone, Set<DayOfWeek> workingDays, LocalDate today) {
        return ChronoUnit.DAYS.between(workingDayOf(line, zone, workingDays), today);
    }
}
