import type { DraftEntry, DraftWrittenPart, DraftWrittenPartEdit, ReportValueSource } from "../api/types";
import type { EntryList } from "./reportDraft";

/** A role as an employer's lines name it: `Title · Dates`. */
export interface RoleLine {
  title: string;
  dates: string;
}

/** The written parts the researcher changed: the report's own by tag, an entry's by its list, position and part. */
export interface WrittenEdits {
  top: Record<string, string>;
  entries: Partial<Record<EntryList, Record<number, Record<string, string>>>>;
}

export const NO_WRITTEN_EDITS: WrittenEdits = { top: {}, entries: {} };

/** One written part of an entry as the panel shows it, under the role it now sits with. */
export interface EntryWrittenPart {
  /** Stable across edits to the entry's lines: the tag, and the stored role the part follows. */
  key: string;
  tag: string;
  label: string;
  role: number | null;
  roleTitle: string | null;
  value: string | null;
  source: ReportValueSource;
  evidence: DraftWrittenPart["evidence"];
}

/*
 * Java's own whitespace, so a pasted non-breaking space reads as the server reads it: its regex `\s` (ASCII only),
 * `\R` and `String.strip()` (Character.isWhitespace, which leaves the non-breaking spaces alone).
 */
const SPACE = "[ \\t\\n\\x0B\\f\\r]";
const NOT_SPACE = "[^ \\t\\n\\x0B\\f\\r]";
const STRIPPED = "[\\t-\\r\\x1C-\\x20\\u1680\\u2000-\\u2006\\u2008-\\u200A\\u2028\\u2029\\u205F\\u3000]";
const LINE_BREAK = /\r\n|[\n\x0B\f\r\x85\u2028\u2029]/;
const BULLET = new RegExp(`^[-•*–]${SPACE}*`);
const LONE_SEPARATOR = new RegExp(`${SPACE}*(?<!${NOT_SPACE})·(?!${NOT_SPACE})${SPACE}*`);
const SPACE_RUN = new RegExp(`${SPACE}+`, "g");
const EDGES = new RegExp(`^${STRIPPED}+|${STRIPPED}+$`, "g");

const strip = (words: string) => words.replace(EDGES, "");

/** The roles in an employer's lines, read as the server reads them. */
export function rolesOf(text: string): RoleLine[] {
  const roles: { title: string; dates: string; remit: boolean; achievements: boolean }[] = [];
  for (const raw of text.split(LINE_BREAK)) {
    const line = strip(raw);
    if (line === "") continue;
    const current = roles.at(-1);
    const bullet = BULLET.exec(line);
    if (current && bullet) {
      if (strip(line.slice(bullet[0].length)) !== "") current.achievements = true;
      continue;
    }
    const separator = LONE_SEPARATOR.exec(line);
    if (separator) {
      roles.push({
        title: line.slice(0, separator.index),
        dates: line.slice(separator.index + separator[0].length),
        remit: false,
        achievements: false,
      });
    } else if (current && !current.remit && !current.achievements) {
      current.remit = true;
    } else {
      roles.push({ title: line, dates: "", remit: false, achievements: false });
    }
  }
  return roles.map(({ title, dates }) => ({ title, dates }));
}

const folded = (words: string) => strip(words).replace(SPACE_RUN, " ").toLowerCase();

/** For each role now, the one it was before: the same title and dates first, then the same title; null when new. */
export function rolesBefore(before: RoleLine[], now: RoleLine[]): (number | null)[] {
  const from: (number | null)[] = now.map(() => null);
  const used = new Set<number>();
  for (const byDates of [true, false]) {
    now.forEach((role, at) => {
      if (from[at] !== null) return;
      const old = before.findIndex(
        (each, index) =>
          !used.has(index) &&
          folded(each.title) === folded(role.title) &&
          (!byDates || folded(each.dates) === folded(role.dates)),
      );
      if (old >= 0) {
        from[at] = old;
        used.add(old);
      }
    });
  }
  return from;
}

/** Most parts one entry carries, as the server holds them. */
const MOST_WRITTEN_PARTS = 60;

/**
 * Which stored role each role now follows for the researcher's own edits: the server's match, and otherwise the role
 * at the same place while nothing was added or taken away, so a typed part outlives a fix to its own role's line.
 */
function editRolesOf(from: readonly (number | null)[], before: number): (number | null)[] {
  if (from.length !== before) return [...from];
  const taken = new Set(from.filter((old): old is number => old !== null));
  return from.map((old, at) => old ?? (taken.has(at) ? null : at));
}

/**
 * An entry's written parts under its lines as they now read: the entry's own, then each role's. Edited lines move a
 * role's part with its role, and a role written in waits to be written, as the server places them; `roleTags` names
 * the parts each role takes, read across the list for an entry that held no role before.
 */
export function entryPartsOf(entry: DraftEntry, text: string, roleTags: readonly RoleTag[]): EntryWrittenPart[] {
  const own = entry.written
    .filter((part) => part.role === null)
    .map((part) => ({ ...shown(part), key: part.tag, role: null, roleTitle: null }));
  const before = rolesOf(entry.text);
  const now = text === entry.text ? before : rolesOf(text);
  const from = text === entry.text ? now.map((_, at) => at) : rolesBefore(before, now);
  const followed = editRolesOf(from, before.length);
  const perRole = now.flatMap((role, at) =>
    roleTags.map((roleTag) => {
      const was =
        from[at] === null
          ? undefined
          : entry.written.find((part) => part.tag === roleTag.tag && part.role === from[at]);
      return {
        key: followed[at] === null ? `${roleTag.tag}+${at}` : `${roleTag.tag}#${followed[at]}`,
        tag: roleTag.tag,
        label: was?.label ?? roleTag.label,
        role: at,
        roleTitle: role.title || null,
        value: was?.value ?? null,
        source: was?.source ?? "none",
        evidence: was?.evidence ?? [],
      };
    }),
  );
  return [...own, ...perRole].slice(0, MOST_WRITTEN_PARTS);
}

export interface RoleTag {
  tag: string;
  label: string;
}

/** The parts each role of an employer takes, in the template's order, read off every entry of the list. */
export function roleTagsOf(entries: readonly DraftEntry[]): RoleTag[] {
  const tags: RoleTag[] = [];
  for (const entry of entries) {
    for (const part of entry.written) {
      if (part.role !== null && !tags.some((each) => each.tag === part.tag)) {
        tags.push({ tag: part.tag, label: part.label });
      }
    }
  }
  return tags;
}

function shown(part: DraftWrittenPart) {
  return { tag: part.tag, label: part.label, value: part.value, source: part.source, evidence: part.evidence };
}

/** Each changed part of an entry, found by the server by its tag and the role it now sits with. */
export function entryWrittenEdits(
  parts: readonly EntryWrittenPart[],
  edits: Record<string, string> | undefined,
): DraftWrittenPartEdit[] {
  if (!edits) return [];
  return parts
    .filter((part) => edits[part.key] !== undefined)
    .map((part) => ({ tag: part.tag, role: part.role, value: edits[part.key] }));
}

export function hasWrittenEdits(edits: WrittenEdits): boolean {
  return (
    Object.keys(edits.top).length > 0 ||
    Object.values(edits.entries).some((list) => list && Object.values(list).some((one) => Object.keys(one).length > 0))
  );
}
