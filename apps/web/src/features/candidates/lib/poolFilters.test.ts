import { describe, expect, it, vi } from "vitest";
import type { DataGridCheckFilter } from "../../../lib/gridFilters";
import type { PoolFilters } from "../api/types";
import { LEGACY_CATALOG } from "./pipelineStatus";
import { NO_POOL_FILTERS, pickedView, poolColumnFilters, type PoolFilterSources } from "./poolFilters";

type Gates = Pick<PoolFilterSources, "showsPrivacyViews" | "showsConsent">;

function filtersFor(gates: Gates, onChange: (update: (current: PoolFilters) => PoolFilters) => void = vi.fn()) {
  return poolColumnFilters(
    NO_POOL_FILTERS,
    (update) => onChange(typeof update === "function" ? update : () => update),
    { name: "", title: "", company: "" },
    vi.fn(),
    { tags: [], staff: [], positions: [], countries: [], catalog: LEGACY_CATALOG, ...gates },
  );
}

function showOptions(gates: Gates): string[] {
  return (filtersFor(gates).view as DataGridCheckFilter).options.map((option) => option.value);
}

describe("the Show filter", () => {
  it("answers one view: a tick from everyone, a second tick replacing the first, an untick back to everyone", () => {
    expect(pickedView(["mine"], "all")).toBe("mine");
    expect(pickedView(["mine", "unplaced"], "mine")).toBe("unplaced");
    expect(pickedView([], "mine")).toBe("all");
    expect(pickedView(["mine"], "mine")).toBe("mine");
  });

  it("keeps the privacy views hidden unless the workspace offers them, and offers no consent view", () => {
    expect(showOptions({ showsPrivacyViews: false, showsConsent: false })).toEqual(["mine", "active", "unplaced"]);
    expect(showOptions({ showsPrivacyViews: true, showsConsent: true })).toEqual([
      "mine",
      "active",
      "unplaced",
      "not_notified",
      "notice_outdated",
    ]);
  });
});

describe("the Consent filter", () => {
  it("offers the five answers under the server's tokens while the workspace tracks consent", () => {
    const consent = filtersFor({ showsPrivacyViews: true, showsConsent: true }).consent as DataGridCheckFilter;
    expect(consent.label).toBe("Consent");
    expect(consent.options).toEqual([
      { value: "all_roles", label: "All roles" },
      { value: "named_roles", label: "Named roles only" },
      { value: "none", label: "No consent yet" },
      { value: "asked", label: "Asked, waiting" },
      { value: "declined", label: "Declined" },
    ]);
  });

  it("asks for the ticked tokens", () => {
    const onChange = vi.fn();
    const consent = filtersFor({ showsPrivacyViews: true, showsConsent: true }, onChange).consent as DataGridCheckFilter;
    consent.onChange(["named_roles", "asked"]);
    const update = onChange.mock.calls[0][0] as (current: PoolFilters) => PoolFilters;
    expect(update(NO_POOL_FILTERS).consent).toEqual(["named_roles", "asked"]);
  });

  it("is not offered while consent is not tracked", () => {
    expect(filtersFor({ showsPrivacyViews: true, showsConsent: false }).consent).toBeUndefined();
  });
});
