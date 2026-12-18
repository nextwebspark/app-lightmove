import { ENGLISH, LANGUAGES, languageOf, PSEUDO, type LanguageSpec } from "./languages";

/** A text in another language, and the start of the SHA-256 of the English it was translated from. */
export interface Translation {
  text: string;
  from: string;
}

export type TranslationFile = Readonly<Record<string, Translation>>;

const STORAGE_KEY = "lm.language";
const PSEUDO_KEY = "lm.pseudo";

// One lazy chunk per language: a reader downloads only their own.
const translationFiles = import.meta.glob<TranslationFile>("../../locales/*.json", { import: "default" });

let current: LanguageSpec = ENGLISH;
let translations: TranslationFile = {};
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
 * Shows `code` from now on: its translations load first, then every listener redraws. The pseudo language, once
 * turned on in this browser, wins over any other until it is turned off.
 */
export async function applyLanguage(code: string | null | undefined): Promise<void> {
  const wanted = pseudoIsOn() ? PSEUDO : (languageOf(code) ?? ENGLISH);
  if (wanted.code === current.code) return;
  showTranslations(wanted, await translationsOf(wanted));
  remember(wanted.code);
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
 * `?pseudo=1` turns the pseudo language on in this browser and `?pseudo=0` off.
 */
export function restoreLanguage(): Promise<void> {
  const asked = new URLSearchParams(window.location.search).get("pseudo");
  if (asked === "1" || asked === "0") storeQuietly(PSEUDO_KEY, asked === "1" ? "1" : null);
  return applyLanguage(storedLanguage() ?? browserLanguage());
}

function pseudoIsOn(): boolean {
  try {
    return localStorage.getItem(PSEUDO_KEY) === "1";
  } catch {
    return false;
  }
}

async function translationsOf(language: LanguageSpec): Promise<TranslationFile> {
  if (language === ENGLISH || language === PSEUDO) return {};
  const load = translationFiles[`../../locales/${language.code}.json`];
  if (!load) return {};
  try {
    return await load();
  } catch {
    // A chunk that fails to load leaves the English, which every text has.
    return {};
  }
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
  for (const tag of navigator.languages ?? [navigator.language]) {
    const base = tag.toLowerCase().split("-")[0];
    const offered = LANGUAGES.find((language) => language.code === base && language.status !== "HIDDEN");
    if (offered) return offered.code;
  }
  return null;
}

function remember(code: string): void {
  if (code !== PSEUDO.code) storeQuietly(STORAGE_KEY, code);
}

function storeQuietly(key: string, value: string | null): void {
  try {
    if (value === null) localStorage.removeItem(key);
    else localStorage.setItem(key, value);
  } catch {
    // Storage refused: the choice holds for this visit.
  }
}
