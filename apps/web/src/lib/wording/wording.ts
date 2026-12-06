import { editedText } from "./wordingStore";

/** Text a super admin may reword without a release: the shipped default, or a published edit once fetched. */
export type WordingKind = "error" | "toast" | "empty-state" | "description" | "help" | "dialog" | "banner";

export interface WordingEntrySpec {
  kind: WordingKind;
  text: string;
  /** Where on the page, when it differs from the module's own area. */
  area?: string;
  /** Longer than the kind's own limit, for a text that already runs past it. */
  maxLength?: number;
}

export interface CataloguedText {
  key: string;
  page: string;
  area: string;
  kind: WordingKind;
  text: string;
  maxLength?: number;
  placeholders: readonly string[];
}

/** Filled as a template literal would print them, so moving a template here changes nothing it shows. */
export type WordingValues = Readonly<Record<string, string | number | boolean | null | undefined>>;

export interface WordingModule<E extends string> {
  has(entry: string): entry is E;
  /** The text as it serves now, its placeholders filled; read outside React, so it does not redraw on a publish. */
  text(entry: E, values?: WordingValues): string;
}

const PLACEHOLDER = /\{([A-Za-z][A-Za-z0-9]*)\}/g;

const catalogue = new Map<string, CataloguedText>();

export function placeholdersOf(text: string): string[] {
  return [...new Set([...text.matchAll(PLACEHOLDER)].map((match) => match[1]))].sort();
}

/** A placeholder with no value stays as written, so a missing value shows rather than vanishing. */
export function fillPlaceholders(text: string, values: WordingValues = {}): string {
  return text.replace(PLACEHOLDER, (whole, name: string) =>
    Object.hasOwn(values, name) ? String(values[name]) : whole,
  );
}

export function defineWording<E extends string>(
  namespace: string,
  meta: { page: string; area?: string },
  entries: Readonly<Record<E, WordingEntrySpec>>,
): WordingModule<E> {
  const keyOf = (entry: E) => `${namespace}.${entry}`;
  for (const [entry, spec] of Object.entries(entries) as [E, WordingEntrySpec][]) {
    const key = keyOf(entry);
    const known = catalogue.get(key);
    // A module edited under the dev server runs again and redefines its own texts; anywhere else a key is one text.
    const same = known && known.text === spec.text && known.kind === spec.kind && known.page === meta.page;
    if (known && !same && !(import.meta.hot && import.meta.env.MODE !== "test")) throw new Error(`Wording ${key} is defined twice`);
    catalogue.set(key, {
      key,
      page: meta.page,
      area: spec.area ?? meta.area ?? meta.page,
      kind: spec.kind,
      text: spec.text,
      maxLength: spec.maxLength,
      placeholders: placeholdersOf(spec.text),
    });
  }
  return {
    has: (entry: string): entry is E => Object.hasOwn(entries, entry),
    text: (entry, values) => fillPlaceholders(servedText(keyOf(entry)), values),
  };
}

/**
 * An edit whose placeholders differ from the shipped text's is not drawn: the server refuses one, and a release
 * that changed the shipped text's placeholders sets an older edit aside.
 */
export function servedText(key: string): string {
  const shipped = catalogue.get(key);
  if (!shipped) throw new Error(`No wording ${key}`);
  const edited = editedText(key);
  if (edited === undefined) return shipped.text;
  const same = placeholdersOf(edited).join(",") === shipped.placeholders.join(",");
  return same ? edited : shipped.text;
}

export function cataloguedTexts(): CataloguedText[] {
  return [...catalogue.values()].sort((a, b) => a.key.localeCompare(b.key));
}
