import { useInfiniteQuery } from "@tanstack/react-query";
import { useMemo, useState, type ReactNode } from "react";
import { Avatar } from "../../../../components/ui/Avatar";
import { PillSelect } from "../../../../components/ui/PillSelect";
import { cn } from "../../../../lib/cn";
import { messageFor } from "../../../../lib/errorCodes";
import * as poolApi from "../../api/poolApi";
import type { TimelineGroup } from "../../api/types";
import { timelineLines } from "../../lib/candidateActivity";
import { usePoolLookups } from "../../lib/usePoolLookups";
import { groupByDay } from "../../lib/timelineGroups";
import { GroupChips } from "./GroupChips";
import { LinesSkeleton, Spinner } from "../../../../components/ui";
import { formatFull, formatInstantTime } from "../../../../lib/datetime";
import { candidatesWording } from "../../wording";

const RANGES = [
  { value: "7", label: "Last 7 days" },
  { value: "30", label: "Last 30 days" },
  { value: "365", label: "Last 12 months" },
  { value: "", label: "All time" },
] as const;

type RangeDays = (typeof RANGES)[number]["value"];

/**
 * Everything recorded across the workspace's people, newest first, by day: who did what to whom, on
 * which position. A line opens that person's drawer on their timeline.
 */
export function ActivityView({ toggle, onOpen }: { toggle: ReactNode; onOpen: (personId: string) => void }) {
  const lookups = usePoolLookups();
  const [actor, setActor] = useState("");
  const [position, setPosition] = useState("");
  const [range, setRange] = useState<RangeDays>("30");
  const [group, setGroup] = useState<TimelineGroup | "">("");

  const from = useMemo(() => {
    if (!range) return "";
    const start = new Date();
    start.setHours(0, 0, 0, 0);
    start.setDate(start.getDate() - Number(range));
    return start.toISOString();
  }, [range]);
  const filters: poolApi.ActivityFilters = { actor, position, group, from };

  const feed = useInfiniteQuery({
    queryKey: poolApi.ACTIVITY_FEED_KEY(filters),
    queryFn: ({ pageParam, signal }) => poolApi.getActivityFeed(filters, pageParam, signal),
    initialPageParam: null as number | null,
    getNextPageParam: (last) => last.nextCursor,
  });
  const entries = feed.data?.pages.flatMap((page) => page.entries) ?? [];

  return (
    <div className="flex min-h-0 flex-1 flex-col">
      <div className="flex min-h-[44px] flex-none flex-wrap items-center gap-x-3.5 gap-y-2 border-b border-u-border bg-u-raised px-3 py-2 sm:px-5 sm:py-1.5">
        {toggle}
        <GroupChips value={group} onChange={setGroup} />
        <div className="flex flex-wrap items-center gap-2 lg:ms-auto">
          <PillSelect label="Who" value={actor} onChange={setActor}>
            <option value="">Everyone</option>
            {lookups.staff.map((member) => (
              <option key={member.userId} value={member.userId}>
                {member.fullName}
              </option>
            ))}
          </PillSelect>
          <PillSelect label="Position" value={position} onChange={setPosition} className="max-w-[280px]">
            <option value="">Every position</option>
            {lookups.positions.map((project) => (
              <option key={project.id} value={project.id}>
                {project.positionTitle}
              </option>
            ))}
          </PillSelect>
          <PillSelect label="When" value={range} onChange={(value) => setRange(value as RangeDays)}>
            {RANGES.map((option) => (
              <option key={option.label} value={option.value}>
                {option.label}
              </option>
            ))}
          </PillSelect>
        </div>
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto px-3 pb-6 sm:px-5">
        <div className="max-w-[1180px]">
          {feed.isError ? (
            <p className="mt-4 text-[13px] text-u-text3">{messageFor(feed.error)}</p>
          ) : feed.isPending ? (
            <LinesSkeleton className="mt-4" lines={5} />
          ) : entries.length === 0 ? (
            <p className="mt-4 text-[13px] text-u-text3">
              {candidatesWording.text("activityView.nothingRecordedForThisFilter")}
            </p>
          ) : (
            <div role="feed" aria-label="Candidate activity" className="mt-1">
              {groupByDay(entries).map(([day, lines]) => (
                <section key={day} aria-label={day}>
                  <h3 className="type-micro-label sticky top-0 z-[1] bg-u-surface py-2 text-u-text3">{day}</h3>
                  <ul className="flex flex-col">
                    {timelineLines(lines, null, { withPerson: true }).map((line, index) => {
                      const entry = lines[index];
                      return (
                        <li key={line.key}>
                          <button
                            type="button"
                            onClick={() => onOpen(entry.personId)}
                            className="flex w-full items-start gap-3 rounded-[8px] px-2 py-2.5 text-start hover:bg-u-raised"
                          >
                            <Avatar
                              id={entry.actorUserId ?? `nobody-${entry.id}`}
                              name={line.actorName}
                              src={entry.actorAvatarUrl}
                              size="md"
                            />
                            <span className="min-w-0 flex-1">
                              <span className="block text-[13px]/[1.5] text-u-text2">
                                <span className="font-semibold text-u-text">{line.actorName}</span> {line.text}
                              </span>
                              {line.detail && (
                                <span
                                  className={cn(
                                    "mt-0.5 block font-mono text-[11px] text-u-text3",
                                    entry.noteExcerpt && "border-s-2 border-u-border-strong ps-2",
                                  )}
                                >
                                  {line.detail}
                                  {line.isEdited && <span className="font-sans"> · Edited</span>}
                                </span>
                              )}
                            </span>
                            <time
                              dateTime={entry.occurredAt}
                              title={formatFull(entry.occurredAt) ?? undefined}
                              className="flex-none font-mono text-[11px] text-u-text3"
                            >
                              {formatInstantTime(entry.occurredAt)}
                            </time>
                          </button>
                        </li>
                      );
                    })}
                  </ul>
                </section>
              ))}
              {feed.hasNextPage && (
                <button
                  type="button"
                  onClick={() => void feed.fetchNextPage()}
                  disabled={feed.isFetchingNextPage}
                  className="inline-flex items-center gap-1.5 mt-3 text-note font-medium text-u-accent hover:underline disabled:opacity-60"
                >
                  {feed.isFetchingNextPage && <Spinner />}
                  Load older activity
                </button>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
