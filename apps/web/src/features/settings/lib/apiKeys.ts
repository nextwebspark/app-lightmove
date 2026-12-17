import { formatInstantDate, formatTimeAgo } from "../../../lib/format";
import type { ApiKey, ApiKeyKind, ApiKeyScope } from "../api/types";

/** Lets a key reach the MCP server; it reads nothing by itself. */
export const MCP_SCOPE: ApiKeyScope = "mcp:use";

/** Lets a key register its own webhook subscriptions; it reads nothing by itself. */
export const WEBHOOKS_SCOPE: ApiKeyScope = "webhooks:subscribe";

/** Opens a door rather than reading anything: a key holding only these reads nothing. */
const ACCESS_SCOPES: readonly ApiKeyScope[] = [WEBHOOKS_SCOPE, MCP_SCOPE];

export interface ApiKeyScopeChoice {
  scope: ApiKeyScope;
  note: string;
  personalData: boolean;
  /** Changes data: offered only where an admin allows changes through keys, and ticks its read with it. */
  writes: boolean;
}

const read = (scope: ApiKeyScope, note: string, personalData = false): ApiKeyScopeChoice => ({
  scope,
  note,
  personalData,
  writes: false,
});
const write = (scope: ApiKeyScope, note: string, personalData = false): ApiKeyScopeChoice => ({
  scope,
  note,
  personalData,
  writes: true,
});

/** Every scope in the API's own order: the reads, then the writes, then `webhooks:subscribe` and `mcp:use`. */
export const API_KEY_SCOPES: readonly ApiKeyScopeChoice[] = [
  read("projects:read", "Positions: title, stage, type, dates and counts."),
  read("companies:read", "Each position's companies — in universe, shortlisted and declined."),
  read("candidates:read", "Each position's executives: profile, company and status."),
  read("candidates.contacts:read", "Their emails and phone numbers.", true),
  read("candidates.compensation:read", "Their salary, bonus, allowances and incentives.", true),
  read("candidates.demographics:read", "Gender, nationality and local-national status your team recorded.", true),
  read("tasks:read", "The tasks on each position's executives: what is due, and for whom."),
  read("documents:read", "The documents on each position's executives, CVs included, and their files.", true),
  read("notes:read", "The notes your team keeps on each position's companies and executives.", true),
  read("people:read", "The people in your talent pool and the tags on them.", true),
  write("projects:write", "Opens positions and sets their target date. Ticks projects:read too."),
  write(
    "companies:write",
    "Adds companies from the market to a position, sets their custom columns and moves their stage. Ticks companies:read too.",
  ),
  write(
    "candidates:write",
    "Adds executives, sets their custom columns, changes their status and stage, and removes them. Ticks candidates:read too.",
  ),
  write("tasks:write", "Plans tasks on executives and marks them done. Ticks tasks:read too."),
  write("documents:write", "Files documents on executives. Ticks documents:read too.", true),
  write(
    "notes:write",
    "Adds notes on companies and executives, as you; a workspace key names the member it writes as. Ticks notes:read too.",
    true,
  ),
  write("people:write", "Tags and untags people in your talent pool. Ticks people:read too."),
  {
    scope: WEBHOOKS_SCOPE,
    note: "Lets an automation tool such as n8n, Zapier or Make send itself the events this key can read. Reads nothing by itself.",
    personalData: false,
    writes: false,
  },
  {
    scope: MCP_SCOPE,
    note: "Lets an AI agent use this key over MCP. Reads nothing by itself — tick what it may read too.",
    personalData: false,
    writes: false,
  },
];

/** The wire's `SERVICE` is a "Workspace" key on screen. */
export const KIND_LABEL: Record<ApiKeyKind, string> = { PERSONAL: "Personal", SERVICE: "Workspace" };

export const DEFAULT_SCOPES: readonly ApiKeyScope[] = ["projects:read", "companies:read", "candidates:read"];

export const EXPIRY_CHOICES = [
  { days: 30, label: "In 30 days" },
  { days: 90, label: "In 90 days" },
  { days: 180, label: "In 180 days" },
  { days: 365, label: "In 1 year" },
] as const;

/** A live key this close to its expiry is flagged, so whoever owns the tool makes the next one in time. */
const EXPIRING_SOON_DAYS = 14;

export type ApiKeyTone = "active" | "soon" | "expired" | "revoked";

export function isPersonalData(scope: ApiKeyScope): boolean {
  return API_KEY_SCOPES.some((choice) => choice.scope === scope && choice.personalData);
}

export function isWrite(scope: ApiKeyScope): boolean {
  return API_KEY_SCOPES.some((choice) => choice.scope === scope && choice.writes);
}

/** The read a write brings with it: `notes:write` ticks `notes:read`. */
export function readOf(scope: ApiKeyScope): ApiKeyScope | null {
  if (!isWrite(scope)) return null;
  const implied = scope.replace(/:write$/, ":read");
  return API_KEY_SCOPES.some((choice) => choice.scope === implied) ? (implied as ApiKeyScope) : null;
}

/** A scope as a chip: personal data in the off-limits tone, a write and `mcp:use` in the accent, the rest plain. */
export function scopeChipClass(scope: ApiKeyScope): string {
  if (isPersonalData(scope)) return "bg-u-offlimits-tint text-u-offlimits";
  return ACCESS_SCOPES.includes(scope) || isWrite(scope)
    ? "bg-u-accent-tint text-u-accent"
    : "bg-u-surface text-u-text2";
}

/** A key holding only `mcp:use` or `webhooks:subscribe` would open a door and read nothing through it. */
export function readsSomething(scopes: readonly ApiKeyScope[]): boolean {
  return scopes.some((scope) => !ACCESS_SCOPES.includes(scope));
}

export function statusOf(key: ApiKey, now: Date = new Date()): { label: string; tone: ApiKeyTone } {
  if (key.status === "REVOKED") return { label: "Revoked", tone: "revoked" };
  if (key.status === "EXPIRED") return { label: "Expired", tone: "expired" };
  const days = Math.ceil((new Date(key.expiresAt).getTime() - now.getTime()) / 86_400_000);
  if (days <= 0) return { label: "Expired", tone: "expired" };
  if (days <= EXPIRING_SOON_DAYS) {
    return { label: `Expires in ${days} ${days === 1 ? "day" : "days"}`, tone: "soon" };
  }
  return { label: "Active", tone: "active" };
}

/** "created 2 Sep 2026 · expires 1 Dec 2026", with whose key it is on the All view. */
export function metaLineOf(key: ApiKey, showOwner: boolean): string {
  const parts: string[] = [];
  if (showOwner && key.kind === "PERSONAL") parts.push(key.ownerName ?? "A former member");
  parts.push(
    `created ${formatInstantDate(key.createdAt)}` +
      (key.kind === "SERVICE" && key.createdByName ? ` by ${key.createdByName}` : ""),
  );
  if (key.status === "REVOKED") {
    parts.push(`revoked ${formatInstantDate(key.revokedAt)}` + (key.revokedByName ? ` by ${key.revokedByName}` : ""));
  } else {
    parts.push(`${key.status === "EXPIRED" ? "expired" : "expires"} ${formatInstantDate(key.expiresAt)}`);
  }
  return parts.join(" · ");
}

export function usageLineOf(key: ApiKey, now: Date = new Date()): string {
  if (!key.lastUsedAt) return "Never used";
  return `Last used ${formatTimeAgo(key.lastUsedAt, now)}${key.lastUsedIp ? ` from ${key.lastUsedIp}` : ""}`;
}


export function expiryDateAfter(days: number, now: Date = new Date()): string {
  const at = new Date(now.getTime() + days * 86_400_000);
  return formatInstantDate(at.toISOString()) ?? "";
}
