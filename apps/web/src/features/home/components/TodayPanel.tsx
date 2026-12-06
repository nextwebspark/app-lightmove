import { Link } from "react-router-dom";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { buttonClassName, LinesSkeleton } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import { formatInstantTime, formatWeekdayDate } from "../../../lib/datetime/format";
import { recordPath } from "../lib/taskPath";
import { isOverAt, lengthOf, type TodayEvent } from "../lib/today";
import { CardEmpty, HomeCard } from "./HomeCard";
import type { MailboxGap } from "./NeedsAttention";
import { homeWording } from "../wording";

/**
 * Today: the meetings on the caller's calendar and the calls they set for today, on one timeline. The next one with
 * an executive gets a nudge to read up on them first.
 */
export function TodayPanel({
  events,
  pending,
  calendarRefused,
  tasksRefused,
  mailboxGap,
  now,
}: {
  events: TodayEvent[];
  pending: boolean;
  calendarRefused: boolean;
  /** Today's call and meeting tasks could not be read. */
  tasksRefused: boolean;
  mailboxGap: MailboxGap;
  now: Date;
}) {
  const next = events.find((event) => !isOverAt(event, now));
  const nextWithPerson = events.find((event) => !isOverAt(event, now) && event.personName);

  return (
    <HomeCard
      title="Today"
      subtitle={<span className="type-micro-label">{formatWeekdayDate(now)}</span>}
      aside={
        !pending && !calendarRefused && !tasksRefused && (
          <span className="text-note text-u-text3">{events.length === 1 ? "1 event" : `${events.length} events`}</span>
        )
      }
    >
      {pending ? (
        <div className="px-5 pb-4">
          <LinesSkeleton lines={3} />
        </div>
      ) : events.length === 0 && tasksRefused ? (
        <CardEmpty
          icon={ICONS.calendar}
          title={homeWording.text("todayPanel.couldntLoadTodayTitle")}
          body={
            calendarRefused
              ? homeWording.text("todayPanel.reloadThePageYourCalendar")
              : homeWording.text("todayPanel.reloadThePageTheCalls")
          }
        />
      ) : events.length === 0 ? (
        mailboxGap === "missing" ? (
          <CardEmpty
            icon={ICONS.calendar}
            title={homeWording.text("todayPanel.noCalendarConnectedTitle")}
            body={homeWording.text("todayPanel.connectYourMailboxAndTodays")}
            action={
              <Link to="/settings/integrations" className={buttonClassName("secondary", "px-3 py-1.5 text-note")}>
                Connect mailbox
              </Link>
            }
          />
        ) : (
          <CardEmpty
            icon={ICONS.calendar}
            title={homeWording.text("todayPanel.aClearDayTitle")}
            body={
              calendarRefused
                ? homeWording.text("todayPanel.couldntReadYourCalendarJust")
                : homeWording.text("todayPanel.noMeetingsWithExecutivesOr")
            }
          />
        )
      ) : (
        <div className="flex h-full flex-col gap-4 px-5 pb-5">
          <ol aria-label="Today's calendar">
            {events.map((event, index) => (
              <TimelineItem
                key={event.key}
                event={event}
                past={isOverAt(event, now)}
                isNext={event === next}
                last={index === events.length - 1}
              />
            ))}
          </ol>
          {calendarRefused && <p className="text-meta text-u-text3">
            {homeWording.text("todayPanel.couldntReadYourCalendarCalls")}
          </p>}
          {tasksRefused && <p className="text-meta text-u-text3">
            {homeWording.text("todayPanel.couldntReadTheCallsYou")}
          </p>}
          {nextWithPerson ? (
            <BeforeNextCall event={nextWithPerson} />
          ) : (
            <p className="mt-auto text-meta text-u-text3">{homeWording.text("todayPanel.thatsEverythingForToday")}</p>
          )}
        </div>
      )}
    </HomeCard>
  );
}

function TimelineItem({ event, past, isNext, last }: { event: TodayEvent; past: boolean; isNext: boolean; last: boolean }) {
  const headline = event.personName && !event.title.includes(event.personName) ? `${event.title} · ${event.personName}` : event.title;
  const where = [event.positionTitle, event.clientName].filter(Boolean).join(" · ");
  const meta = [event.minutes !== null ? lengthOf(event.minutes) : event.taskLabel, event.videoProvider].filter(Boolean).join(" · ");

  return (
    <li className="grid grid-cols-[44px_minmax(0,1fr)] gap-3">
      <span className={cn("pt-px font-mono text-note", isNext ? "text-u-accent" : "text-u-text3")}>
        {formatInstantTime(event.startsAt)}
      </span>
      <div className={cn("relative border-l border-u-border pl-4", !last && "pb-4")}>
        <span
          aria-hidden="true"
          className={cn(
            "absolute -left-[4.5px] top-1.5 size-2 rounded-full",
            isNext ? "bg-u-accent" : past ? "bg-u-border-strong" : "bg-u-text3",
          )}
        />
        <div className={cn("text-body font-medium", past && "text-u-text2")}>{headline}</div>
        {where && <div className="truncate text-meta text-u-text3">{where}</div>}
        {meta && (
          <div className="mt-0.5 flex items-center gap-1.5 text-meta text-u-text3">
            <Icon d={event.videoProvider ? ICONS.video : ICONS.phone} size={12} className="flex-none" />
            {meta}
            {event.joinUrl && (
              <a
                href={event.joinUrl}
                target="_blank"
                rel="noreferrer"
                className="ml-1 font-medium text-u-accent hover:underline"
              >
                Join
              </a>
            )}
          </div>
        )}
      </div>
    </li>
  );
}

function BeforeNextCall({ event }: { event: TodayEvent }) {
  const firstName = event.personName?.split(/\s+/)[0];
  return (
    <div className="mt-auto rounded-u-chip border border-u-border bg-u-raised px-4 py-3">
      <div className="flex items-center gap-2 text-body font-medium">
        <Icon d={ICONS.fileText} size={14} className="text-u-text2" />
        {homeWording.text("todayPanel.beforeYourNextCall")}
      </div>
      <p className="mt-1 text-note text-u-text3">
        {firstName != null
          ? homeWording.text("todayPanel.reviewTheirProfileAndNotes", { firstName })
          : homeWording.text("todayPanel.reviewThemProfileAndNotes")}
      </p>
      <Link
        to={recordPath(event.projectId ?? "", event.candidateId, event.personId)}
        className="mt-2 inline-flex items-center gap-1 text-note font-medium text-u-accent hover:underline"
      >
        View executive
        <Icon d={ICONS.arrowRight} size={12} />
      </Link>
    </div>
  );
}
