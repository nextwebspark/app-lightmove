import { ENGLISH, LANGUAGES, languageOf, PSEUDO, type LanguageSpec } from "./languages";

/** A text in another language, and the start of the SHA-256 of the English it was translated from. */
export interface Translation {
  text: string;
  from: string;
}

export type TranslationFile = Readonly<Record<string, Translation>>;

const STORAGE_KEY = "lm.language";
const PSEUDO_KEY = "lm.pseudo";
/** How long the first paint waits for a language's file before it draws in English. */
const FIRST_PAINT_WAIT_MS = 3000;

// One lazy chunk per language: a reader downloads only their own.
const translationFiles = import.meta.glob<TranslationFile>("../../locales/*.json", { import: "default" });

let current: LanguageSpec = ENGLISH;
let translations: TranslationFile = {};
let pending: { language: LanguageSpec; file: TranslationFile } | null = null;
let latestRequest = 0;
let workspaceMode = "other";
let revision = 0;
const listeners = new Set<() => void>();

export function currentLanguage(): LanguageSpec {
  return current;
}

export function translationOf(key: string): string | undefined {
  return Object.hasOwn(translations, key) ? translations[key].text : undefined;
}

/** The workspace's mode, lower-cased, which a translation may choose its words by (`{mode, select, agency {…} …}`). */
export function currentWorkspaceMode(): string {
  return workspaceMode;
}

export function setWorkspaceMode(mode: string | null | undefined): void {
  workspaceMode = mode ? mode.toLowerCase() : "other";
}

export function subscribeLanguage(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function languageRevision(): number {
  return revision;
}

/**
 * Loads `code`'s translations, then shows them: at once when `now` (a person's own choice, the first paint), else at
 * the next navigation (`LanguageBoundary`). A page mid-way through one-time work, such as redeeming a link, is never
 * drawn again under it. The latest request wins; a file that fails to load changes nothing.
 */
export async function applyLanguage(code: string | null | undefined, options: { now?: boolean } = {}): Promise<void> {
  const wanted = pseudoIsOn() ? PSEUDO : (languageOf(code) ?? ENGLISH);
  const request = ++latestRequest;
  if (wanted === current) {
    pending = null;
    return;
  }
  if (wanted !== pending?.language) {
    let file: TranslationFile;
    try {
      file = await translationsOf(wanted);
    } catch {
      return;
    }
    if (request !== latestRequest) return;
    pending = { language: wanted, file };
  }
  if (options.now) showPendingLanguage();
}

/** Shows a language waiting since sign-in; `LanguageBoundary` calls it as a navigation begins. */
export function showPendingLanguage(): void {
  if (!pending) return;
  showTranslations(pending.language, pending.file);
  remember(pending.language.code);
  pending = null;
}

/** Shows `language` with these translations at once, as a test sets them up. */
export function showTranslations(language: LanguageSpec, file: TranslationFile): void {
  current = language;
  translations = file;
  revision += 1;
  document.documentElement.lang = language === PSEUDO ? "en" : language.code;
  listeners.forEach((listener) => listener());
}

/**
 * Before the first paint: the language this browser last showed, else the first of its own languages Uncava offers.
 * It waits for the language's file no longer than `FIRST_PAINT_WAIT_MS`; a file arriving later waits for the next
 * navigation. `?pseudo=1` turns the pseudo language on for this tab, `?pseudo=0` off.
 */
export async function restoreLanguage(): Promise<void> {
  const asked = new URLSearchParams(window.location.search).get("pseudo");
  if (asked === "1" || asked === "0") storeQuietly(sessionStorage, PSEUDO_KEY, asked === "1" ? "1" : null);
  const options = { now: true };
  let timer: ReturnType<typeof setTimeout> | undefined;
  const waited = new Promise<void>((resolve) => {
    timer = setTimeout(() => {
      options.now = false;
      resolve();
    }, FIRST_PAINT_WAIT_MS);
  });
  await Promise.race([applyLanguage(storedLanguage() ?? browserLanguage(), options), waited]);
  clearTimeout(timer);
}

function pseudoIsOn(): boolean {
  try {
    return sessionStorage.getItem(PSEUDO_KEY) === "1";
  } catch {
    return false;
  }
}

async function translationsOf(language: LanguageSpec): Promise<TranslationFile> {
  if (language === ENGLISH || language === PSEUDO) return {};
  const load = translationFiles[`../../locales/${language.code}.json`];
  return load ? load() : {};
}

function storedLanguage(): string | null {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    return languageOf(stored) ? stored : null;
  } catch {
    return null;
  }
}

/** Only a language offered to everyone: one still hidden waits until a person picks it. */
function browserLanguage(): string | null {
  const tags = navigator.languages ?? (navigator.language ? [navigator.language] : []);
  for (const tag of tags) {
    const base = tag.toLowerCase().split("-")[0];
    const offered = LANGUAGES.find((language) => language.code === base && language.status !== "HIDDEN");
    if (offered) return offered.code;
  }
  return null;
}

function remember(code: string): void {
  if (code !== PSEUDO.code) storeQuietly(localStorage, STORAGE_KEY, code);
}

function storeQuietly(storage: Storage, key: string, value: string | null): void {
  try {
    if (value === null) storage.removeItem(key);
    else storage.setItem(key, value);
  } catch {
    // Storage refused: the choice holds for this visit.
  }
}
