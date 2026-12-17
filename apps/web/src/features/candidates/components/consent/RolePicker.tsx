import { useState } from "react";
import { CheckBox } from "../../../../components/ui/FilterCheckRow";
import { cn } from "../../../../lib/cn";
import type { ConsentRoleOption } from "../../lib/consentChoice";
import { candidatesWording } from "../../wording";

const ROLE_SEARCH_FROM = 9;

/**
 * Outside a position, the roles a yes to only some may name: the person's positions the viewer works on, open ones
 * first. One already a yes stays ticked and locked; the server refuses any other position.
 */
export function RolePicker({
  roles,
  held,
  ticked,
  onTicked,
  hiddenCount,
  error,
}: {
  roles: readonly ConsentRoleOption[];
  held: readonly string[];
  ticked: readonly string[];
  onTicked: (next: string[]) => void;
  /** Their positions the viewer does not work on: counted, never named. */
  hiddenCount: number;
  error: string | null;
}) {
  const [query, setQuery] = useState("");
  const needle = query.trim().toLowerCase();
  const shown = roles.filter((role) => !needle || role.title.toLowerCase().includes(needle));
  const open = shown.filter((role) => !role.closed);
  const closed = shown.filter((role) => role.closed);
  // Select all and Clear act on the roles in view: a filter never ticks a role nobody looked at into a consent record.
  const tickable = shown.filter((role) => !held.includes(role.projectId)).map((role) => role.projectId);
  const covered = roles.filter((role) => held.includes(role.projectId) || ticked.includes(role.projectId)).length;
  const allTicked = tickable.length > 0 && tickable.every((id) => ticked.includes(id));
  const tickAll = () =>
    onTicked(allTicked ? ticked.filter((id) => !tickable.includes(id)) : [...new Set([...ticked, ...tickable])]);
  const toggle = (projectId: string) =>
    onTicked(ticked.includes(projectId) ? ticked.filter((id) => id !== projectId) : [...ticked, projectId]);

  const row = (role: ConsentRoleOption) => {
    const isHeld = held.includes(role.projectId);
    const on = isHeld || ticked.includes(role.projectId);
    return (
      <button
        key={role.projectId}
        type="button"
        role="checkbox"
        aria-checked={on}
        disabled={isHeld}
        onClick={() => toggle(role.projectId)}
        className="flex w-full items-center gap-2.5 rounded-md px-2 py-1.5 text-start hover:bg-u-surface disabled:cursor-default disabled:hover:bg-transparent"
      >
        <CheckBox checked={on} size="sm" />
        <span className={cn("min-w-0 flex-1 truncate text-note font-medium", role.closed ? "text-u-text2" : "text-u-text")}>
          {role.title}
        </span>
        <span className="flex-none font-mono text-meta text-u-text3">{isHeld ? "Already a yes" : role.detail}</span>
      </button>
    );
  };

  return (
    <div
      role="group"
      aria-label="Roles they agreed to"
      className="mt-2 grid gap-0.5 rounded-u-card border border-u-border bg-u-raised p-1.5"
    >
      {roles.length > 0 && (
        <div className="flex items-center gap-3 px-2 pt-0.5 pb-1">
          <span className="min-w-0 flex-1 font-mono text-meta text-u-text3">
            Tick the roles they said yes to ·{" "}
            <b className="font-semibold text-u-text">
              {covered} of {roles.length}
            </b>
          </span>
          {tickable.length > 1 && (
            <button
              type="button"
              onClick={tickAll}
              className="flex-none text-meta font-semibold text-u-accent hover:underline"
            >
              {allTicked ? "Clear" : "Select all"}
            </button>
          )}
        </div>
      )}
      {roles.length >= ROLE_SEARCH_FROM && (
        <input
          type="search"
          aria-label="Find a role"
          placeholder="Find a role…"
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          className="mx-1 mb-1 h-7 rounded-md border border-u-border bg-u-surface px-2 text-note text-u-text placeholder:text-u-text3"
        />
      )}
      {roles.length === 0 && (
        <p className="px-2 py-1.5 text-note text-u-text3">
          {candidatesWording.text("rolePicker.noneOfTheirPositionsIs")}
        </p>
      )}
      {roles.length > 0 && shown.length === 0 && (
        <p className="px-2 py-1.5 text-note text-u-text3">
          {candidatesWording.text("rolePicker.noRoleMatches", {
            query: query.trim(),
          })}
        </p>
      )}
      {open.map(row)}
      {closed.length > 0 && (
        <>
          <div className="px-2 pt-2 pb-0.5 type-micro-label text-u-text3">Closed</div>
          {closed.map(row)}
        </>
      )}
      {hiddenCount > 0 && (
        <p className="mt-1 border-t border-u-border px-2 pt-1.5 font-mono text-meta text-u-text3">
          {hiddenCount === 1
            ? candidatesWording.text("rolePicker.otherPositionIsntYoursTo")
            : candidatesWording.text("rolePicker.otherPositionsArentYoursTo", { hiddenCount })}
        </p>
      )}
      {error && (
        <p role="alert" className="px-2 text-meta text-u-offlimits">
          {error}
        </p>
      )}
    </div>
  );
}
