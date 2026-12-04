import type { ReactNode } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { cn } from "../../../lib/cn";

/** One section of the review panel, anchored for the rail: its micro-label title, a hint beside it, then its rows. */
export function ReviewSection({
  id,
  title,
  hint,
  last = false,
  children,
}: {
  id: string;
  title: string;
  hint?: string;
  last?: boolean;
  children: ReactNode;
}) {
  return (
    <section
      id={`cr-${id}`}
      aria-labelledby={`cr-${id}-title`}
      className={cn("pb-1.5 pt-4", !last && "border-b border-u-border")}
    >
      <div className="flex flex-wrap items-baseline gap-x-2.5">
        <h3 id={`cr-${id}-title`} className="m-0 font-mono type-micro-label text-u-text3">
          {title}
        </h3>
        {hint && <span className="font-mono text-meta text-u-text3">· {hint}</span>}
      </div>
      {children}
    </section>
  );
}

export function ValueRow({
  id,
  label,
  chip,
  children,
}: {
  id: string;
  label: string;
  chip: ReactNode;
  children: ReactNode;
}) {
  return (
    <div className="py-3">
      <div className="mb-1.5 flex items-center gap-2">
        <label htmlFor={id} className="min-w-0 flex-1 text-note font-semibold text-u-text">
          {label}
        </label>
        {chip}
      </div>
      {children}
    </div>
  );
}

/** A value the report takes as it is elsewhere — the package, the date, the consultant — shown, never edited here. */
export function ReadOnlyRow({
  label,
  chip,
  note,
  children,
}: {
  label: string;
  chip: ReactNode;
  note?: string;
  children: ReactNode;
}) {
  return (
    <div className="py-3">
      <div className="mb-1.5 flex items-center gap-2">
        <span className="min-w-0 flex-1 text-note font-semibold text-u-text">{label}</span>
        {chip}
      </div>
      <div className="rounded-u-control border border-u-border bg-u-raised px-2.5 py-2 text-body text-u-text2">
        {children}
      </div>
      {note && <p className="mt-1.5 text-meta text-u-text3">{note}</p>}
    </div>
  );
}

export function NoticeLine({ tone, children }: { tone: "info" | "warn"; children: ReactNode }) {
  return (
    <div
      role="note"
      className={cn(
        "mt-3 flex gap-2 rounded-u-control border px-3 py-2.5 text-meta text-u-text2",
        tone === "info" ? "border-u-inferred/35 bg-u-inferred-tint" : "border-u-signal/40 bg-u-signal-tint",
      )}
    >
      <Icon
        d={tone === "info" ? ICONS.info : ICONS.warning}
        size={14}
        className={cn("mt-0.5 flex-none", tone === "info" ? "text-u-inferred" : "text-u-signal")}
      />
      <span>{children}</span>
    </div>
  );
}

export function EmptyLine({ children }: { children: ReactNode }) {
  return <p className="mt-2 pb-2 text-meta text-u-text3">{children}</p>;
}
