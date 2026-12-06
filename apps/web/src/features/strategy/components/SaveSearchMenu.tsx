import { useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Popover } from "../../../components/ui/Popover";
import { TOOLBAR_COUNT_ACCENT, TOOLBAR_MENU, ToolbarLabel } from "../../../components/ui/Toolbar";
import { cn } from "../../../lib/cn";
import type { SavedSearch, SearchVisibility } from "../api/types";
import { SavedSearchRow } from "./SavedSearchRow";
import { strategyWording } from "../wording";

type TabId = "mine" | "shared";

const CHIP = "inline-flex items-center gap-1 rounded-[6px] px-2 py-[5px] font-sans transition";

/**
 * "Save Search": names a filter, lists saved ones, loads one back — a client-side apply plus the ordinary autosave, so
 * loading and clicking a chip share one path. Mine and Shared overlap on purpose: your own shared search is in both.
 */
export function SaveSearchMenu({
  searches,
  isActive,
  viewerId,
  onSave,
  onLoad,
  onRename,
  onSetVisibility,
  onOverwrite,
  onDelete,
  saving,
}: {
  /** One kind's searches: the mode on screen decides which, and which filter "active" compares. */
  searches: SavedSearch[];
  /** The search's filter is the one the sidebar is showing. */
  isActive: (search: SavedSearch) => boolean;
  viewerId: string | null;
  onSave: (name: string, visibility: SearchVisibility) => void;
  onLoad: (search: SavedSearch) => void;
  onRename: (searchId: string, name: string) => void;
  onSetVisibility: (searchId: string, visibility: SearchVisibility) => void;
  onOverwrite: (searchId: string) => void;
  onDelete: (searchId: string) => void;
  saving: boolean;
}) {
  const [name, setName] = useState("");
  const [visibility, setVisibility] = useState<SearchVisibility>("SHARED");
  const [tab, setTab] = useState<TabId | null>(null);

  const mine = searches.filter((search) => search.createdById === viewerId);
  const shared = searches.filter((search) => search.visibility === "SHARED");

  // Shared is the mandate's list and the one to open on — except for a viewer whose searches are all
  // private, who would otherwise be told there is nothing here under a trigger badge counting theirs.
  const selected = tab ?? (shared.length === 0 && mine.length > 0 ? "mine" : "shared");
  const listed = selected === "mine" ? mine : shared;

  const submit = () => {
    const trimmed = name.trim();
    if (!trimmed) return;
    onSave(trimmed, visibility);
    setName("");
    setTab(visibility === "PRIVATE" ? "mine" : "shared");
  };

  return (
    <Popover
      width={360}
      title="Save Search"
      triggerClassName={TOOLBAR_MENU}
      trigger={() => (
        <>
          <Icon
            d="M12 17v5M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7h1a2 2 0 0 0 0-4H8a2 2 0 0 0 0 4h1Z"
            size={15}
            className="flex-none"
          />
          <ToolbarLabel>Save Search</ToolbarLabel>
          {searches.length > 0 && <span className={TOOLBAR_COUNT_ACCENT}>{searches.length}</span>}
        </>
      )}
    >
      {(close) => (
        <>
          <div className="flex items-center gap-1.5 p-1">
            <input
              value={name}
              onChange={(event) => setName(event.target.value)}
              onKeyDown={(event) => event.key === "Enter" && submit()}
              placeholder="Name this search…"
              aria-label="Name this search"
              maxLength={120}
              className="w-full rounded-[7px] border border-u-border-strong bg-u-raised px-2.5 py-[7px] font-sans text-[13px] text-u-text outline-none placeholder:text-u-text3 focus:border-u-text3"
            />
            <button
              type="button"
              onClick={submit}
              disabled={saving || name.trim().length === 0}
              className="flex-none rounded-[7px] border border-u-accent bg-u-accent-tint px-2.5 py-[7px] font-sans text-[12.5px] font-semibold text-u-accent transition hover:brightness-105 disabled:opacity-40"
            >
              Save
            </button>
          </div>

          <div className="flex items-center gap-1 px-1 pb-1" role="radiogroup" aria-label="Who can see it">
            {(["SHARED", "PRIVATE"] as const).map((tier) => (
              <button
                key={tier}
                type="button"
                role="radio"
                aria-checked={visibility === tier}
                onClick={() => setVisibility(tier)}
                className={cn(
                  CHIP,
                  "text-[11.5px]",
                  visibility === tier ? "bg-u-raised text-u-text" : "text-u-text3 hover:text-u-text2",
                )}
              >
                <Icon d={tier === "PRIVATE" ? ICONS.lock : ICONS.members} size={12} />
                {tier === "PRIVATE" ? "Only me" : "The team"}
              </button>
            ))}
          </div>

          <div className="mx-1 my-1.5 h-px bg-u-border" />

          {/* A radiogroup, not a tablist: it is the same two-chip control as the tier picker above,
              and a tablist owes the reader aria-controls, a labelled panel and arrow-key movement
              that a pair of chips in a dropdown does not otherwise need. */}
          <div className="flex items-center gap-1 px-1 pb-1.5" role="radiogroup" aria-label="Which searches">
            {(["mine", "shared"] as const).map((id) => (
              <button
                key={id}
                type="button"
                role="radio"
                aria-checked={selected === id}
                onClick={() => setTab(id)}
                className={cn(
                  CHIP,
                  "text-[12px]",
                  selected === id ? "bg-u-raised font-semibold text-u-text" : "text-u-text3 hover:text-u-text2",
                )}
              >
                {id === "mine" ? "Mine" : "Shared"} ({id === "mine" ? mine.length : shared.length})
              </button>
            ))}
          </div>

          {listed.length === 0 ? (
            <p className="px-2.5 py-2 font-sans text-[12.5px] text-u-text3">
              {selected === "mine"
                ? strategyWording.text("saveSearchMenu.youHaveNotSavedA")
                : strategyWording.text("saveSearchMenu.nothingSharedWithTheMandate")}
            </p>
          ) : (
            listed.map((search) => (
              <SavedSearchRow
                key={search.id}
                search={search}
                tab={selected}
                isMine={search.createdById === viewerId}
                isActive={isActive(search)}
                onRename={onRename}
                onSetVisibility={onSetVisibility}
                onOverwrite={onOverwrite}
                onDelete={onDelete}
                onLoad={() => {
                  onLoad(search);
                  close();
                }}
              />
            ))
          )}
        </>
      )}
    </Popover>
  );
}
