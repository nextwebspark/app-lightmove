import { Icon, ICONS } from "../../../components/layout/Icon";
import type { AssistantHandoff } from "../api/types";

/** A link under the answer to the screen where the consultant does what the assistant may not; the address is ours. */
export function AssistantHandoffCard({ handoff }: { handoff: AssistantHandoff }) {
  return (
    <a
      href={handoff.url}
      className="flex items-center gap-2.5 rounded-u-chip border border-u-accent bg-u-surface px-3 py-2.5 no-underline hover:bg-u-inferred-tint"
    >
      <span className="grid size-[26px] flex-none place-items-center rounded-u-control bg-u-inferred-tint text-u-inferred">
        <Icon d={iconOf(handoff.action)} size={14} />
      </span>
      <span className="min-w-0 flex-1 font-sans text-note font-medium text-u-text">{handoff.label}</span>
      <span className="font-sans text-meta font-medium text-u-accent">Open ↗</span>
    </a>
  );
}

function iconOf(action: string): string {
  if (action === "send_email" || action === "enrol_in_sequence") return ICONS.mail;
  if (action === "book_meeting") return ICONS.calendar;
  return ICONS.arrowRight;
}
