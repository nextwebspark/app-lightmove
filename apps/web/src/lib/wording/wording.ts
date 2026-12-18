import { parse, TYPE, type MessageFormatElement } from "@formatjs/icu-messageformat-parser";
import { IntlMessageFormat } from "intl-messageformat";
import { Children, type ReactNode } from "react";
import { currentLanguage, currentWorkspaceMode, translationOf } from "../language/languageStore";
import { ENGLISH, PSEUDO, type LanguageSpec } from "../language/languages";
import { pseudoOf } from "../language/pseudo";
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

/** What a text's tags draw: `<b>…</b>` in a text calls `b` with what it wraps. */
export type WordingTags = Readonly<Record<string, (chunks: ReactNode[]) => ReactNode>>;

export interface WordingModule<E extends string> {
  has(entry: string): entry is E;
  /** The text as it serves now, in the reader's language, filled; read outside React, so it does not redraw itself. */
  text(entry: E, values?: WordingValues): string;
  /** As {@link text}, for a text whose words wrap markup: each tag in it is drawn by its function in `tags`. */
  rich(entry: E, values: WordingValues, tags: WordingTags): ReactNode[];
}

/** The workspace's mode, which a translation may choose its words by where a noun changes with grammar. */
export const WORKSPACE_MODE = "mode";

const PLACEHOLDER = /\{([A-Za-z][A-Za-z0-9]*)\}/g;
/** In a message, a straight apostrophe before a brace, a `#`, a bar or a tag quotes it: `l'{name}` loses its name. */
const QUOTING_APOSTROPHE = /(?<!')'(?=[{}#|<])/;
/** A plural or a select starts `{name,`: a text without one is plain, and is never parsed. */
const CHOICE = /\{\s*[A-Za-z][A-Za-z0-9]*\s*,/;
const ARGUMENT_NAME = /^[A-Za-z][A-Za-z0-9]*$/;

const catalogue = new Map<string, CataloguedText>();

interface Reading {
  arguments: readonly string[];
  /** The arguments a plural counts by, which must be numbers. */
  counts: readonly string[];
  /** Whether it holds a plural or a select: only such a text is read as a message; a plain one fills as before. */
  choosesWords: boolean;
}

const readings = new Map<string, Reading | null>();
const formatters = new Map<string, IntlMessageFormat>();

export function placeholdersOf(text: string): string[] {
  const reading = readingOf(text);
  if (reading?.choosesWords) return [...reading.arguments];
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
    text: (entry, values) => textOf(keyOf(entry), values),
    rich: (entry, values, tags) => richOf(keyOf(entry), values, tags),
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

/**
 * The text a reader in the current language gets: its translation while that names no argument the English lacks
 * beyond the workspace's mode, else the English. A translation of older English still serves.
 */
export function textInLanguage(key: string): { text: string; language: LanguageSpec } {
  const english = servedText(key);
  const language = currentLanguage();
  if (language === ENGLISH) return { text: english, language };
  if (language === PSEUDO) return { text: pseudoOf(english), language };
  const translated = translationOf(key);
  if (translated !== undefined && translationServes(key, translated)) return { text: translated, language };
  return { text: english, language: ENGLISH };
}

export function cataloguedTexts(): CataloguedText[] {
  return [...catalogue.values()].sort((a, b) => a.key.localeCompare(b.key));
}

/** How a text with braces reads: its arguments, and whether it chooses words; null when it is no message we serve. */
export function readingOf(text: string): Reading | null {
  let reading = readings.get(text);
  if (reading === undefined) {
    reading = CHOICE.test(text) ? read(text) : plainReading(text);
    readings.set(text, reading);
  }
  return reading;
}

function plainReading(text: string): Reading | null {
  if (hasStrayBrace(text)) return null;
  const names = [...new Set([...text.matchAll(PLACEHOLDER)].map((match) => match[1]))].sort();
  return { arguments: names, counts: [], choosesWords: false };
}

/** Whether a message's straight apostrophe would quote what follows it; write ’ or `''` instead. */
export function quotesSyntax(text: string): boolean {
  return QUOTING_APOSTROPHE.test(text);
}

/** A brace that is not part of a `{name}` placeholder: a plural or a select counts as one. */
export function hasStrayBrace(text: string): boolean {
  const withoutPlaceholders = text.replace(PLACEHOLDER, "");
  return withoutPlaceholders.includes("{") || withoutPlaceholders.includes("}");
}

function translationServes(key: string, translated: string): boolean {
  const shipped = catalogue.get(key);
  // A text that ships with literal braces (a template's {{#tags}}) keeps the right to them in every language.
  if (hasStrayBrace(translated) && !readingOf(translated)?.choosesWords && !hasStrayBrace(shipped?.text ?? "")) return false;
  if (readingOf(translated)?.choosesWords && quotesSyntax(translated)) return false;
  const allowed = new Set([...(shipped?.placeholders ?? []), WORKSPACE_MODE]);
  return placeholdersOf(translated).every((name) => allowed.has(name));
}

function textOf(key: string, values: WordingValues = {}): string {
  const { text, language } = textInLanguage(key);
  const english = servedText(key);
  return formatted(text, language, values) ?? formatted(english, ENGLISH, values) ?? fillPlaceholders(english, values);
}

function richOf(key: string, values: WordingValues, tags: WordingTags): ReactNode[] {
  const { text, language } = textInLanguage(key);
  for (const [written, locale] of [
    [text, language.formatLocale],
    [servedText(key), ENGLISH.formatLocale],
  ] as const) {
    // A plain text's apostrophes are its own words, never ICU quoting: "Don't" and l'<b>{name}</b> stay as written.
    const pattern = readingOf(written)?.choosesWords ? written : written.replaceAll("'", "''");
    const counts = readingOf(pattern)?.counts ?? [];
    if (!counts.every((name) => Number.isFinite(Number(values[name] ?? Number.NaN)))) continue;
    try {
      const drawn = formatterOf(pattern, locale, true).format<ReactNode>({ ...argumentsFor(pattern, values), ...tags });
      return Children.toArray(drawn);
    } catch {
      // Its values or tags do not fit: the next reading, then the plain text.
    }
  }
  return [textOf(key, values)];
}

/** Null when the text's values do not fit it, as a plural given no number. */
function formatted(text: string, language: LanguageSpec, values: WordingValues): string | null {
  const reading = readingOf(text);
  if (!reading?.choosesWords) return fillPlaceholders(text, values);
  if (!reading.counts.every((name) => Number.isFinite(Number(values[name] ?? Number.NaN)))) return null;
  try {
    return String(formatterOf(text, language.formatLocale, false).format(argumentsFor(text, values)));
  } catch {
    return null;
  }
}

function formatterOf(text: string, locale: string, withTags: boolean): IntlMessageFormat {
  const cacheKey = `${locale}\u0000${withTags ? "tags" : "text"}\u0000${text}`;
  let formatter = formatters.get(cacheKey);
  if (!formatter) {
    formatter = new IntlMessageFormat(text, locale, undefined, { ignoreTag: !withTags });
    formatters.set(cacheKey, formatter);
  }
  return formatter;
}

/** Every argument the text names gets a value: the caller's, the workspace's mode, or its own name in braces. */
function argumentsFor(text: string, values: WordingValues): Record<string, string | number> {
  const names = readingOf(text)?.arguments ?? placeholdersOf(text);
  return Object.fromEntries(
    names.map((name) => {
      const value = Object.hasOwn(values, name) ? values[name] : undefined;
      if (typeof value === "number") return [name, value];
      if (value !== undefined && value !== null) return [name, String(value)];
      if (name === WORKSPACE_MODE) return [name, currentWorkspaceMode()];
      return [name, `{${name}}`];
    }),
  );
}

function read(text: string): Reading | null {
  let elements: MessageFormatElement[];
  try {
    elements = parse(text, { ignoreTag: true });
  } catch {
    return null;
  }
  const names = new Set<string>();
  const counts = new Set<string>();
  let choosesWords = false;
  const walk = (list: MessageFormatElement[]): boolean =>
    list.every((element) => {
      switch (element.type) {
        case TYPE.literal:
        case TYPE.pound:
          return true;
        case TYPE.argument:
          names.add(element.value);
          return ARGUMENT_NAME.test(element.value);
        case TYPE.select:
        case TYPE.plural:
          if (element.type === TYPE.plural && element.pluralType === "ordinal") return false;
          names.add(element.value);
          if (element.type === TYPE.plural) counts.add(element.value);
          choosesWords = true;
          return ARGUMENT_NAME.test(element.value) && Object.values(element.options).every((option) => walk(option.value));
        default:
          return false;
      }
    });
  return walk(elements) ? { arguments: [...names].sort(), counts: [...counts], choosesWords } : null;
}
