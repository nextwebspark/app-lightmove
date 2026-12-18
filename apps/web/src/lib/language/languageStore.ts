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
let reloadPending = false;
/** A language whose file did not arrive for this page: loading the page again for it would only draw English again. */
let unavailable: string | null = null;
let workspaceMode = "other";

/** How a page loads again in a new language; a test watches it. */
export const languagePage = {
  reload(): void {
    window.location.reload();
  },
};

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

/**
 * Makes `code` the language this browser shows. A page is drawn in one language from its first paint to its last, so
 * a new one takes effect with a fresh load of the page: at once for a person's own choice (`now`), else at the next
 * navigation (`LanguageBoundary`), so a page mid-way through one-time work, such as redeeming a link, finishes first.
 */
export function applyLanguage(code: string | null | undefined, options: { now?: boolean } = {}): void {
  if (pseudoIsOn()) return;
  const wanted = languageOf(code) ?? ENGLISH;
  // A browser that keeps nothing cannot carry a language across a load, so it stays in the one it drew.
  if (wanted === current || wanted.code === unavailable || !remember(wanted.code)) {
    reloadPending = false;
    return;
  }
  reloadPending = true;
  if (options.now) languagePage.reload();
}

/** Whether the next navigation loads the page afresh, in a language that arrived since this page was drawn. */
export function languageReloadPending(): boolean {
  return reloadPending;
}

/** Shows `language` with these translations, as the first paint does and a test sets up. */
export function showTranslations(language: LanguageSpec, file: TranslationFile): void {
  current = language;
  translations = file;
  reloadPending = false;
  document.documentElement.lang = language === PSEUDO ? "en" : language.code;
}

/**
 * Before the first paint: the language this browser last showed, else the first of its own languages Uncava offers.
 * It waits for the language's file no longer than `FIRST_PAINT_WAIT_MS`, then draws in English, and asks for no
 * further load on that language's account until the next page load tries again. `?pseudo=1` turns the pseudo
 * language on for this tab, `?pseudo=0` off.
 */
export async function restoreLanguage(): Promise<void> {
  const asked = new URLSearchParams(window.location.search).get("pseudo");
  if (asked === "1" || asked === "0") storeQuietly("session", PSEUDO_KEY, asked === "1" ? "1" : null);
  if (pseudoIsOn()) {
    showTranslations(PSEUDO, {});
    return;
  }
  const language = languageOf(storedLanguage() ?? browserLanguage()) ?? ENGLISH;
  if (language === ENGLISH) return;
  const load = translationFiles[`../../locales/${language.code}.json`];
  let timer: ReturnType<typeof setTimeout> | undefined;
  const waited = new Promise<null>((resolve) => {
    timer = setTimeout(() => resolve(null), FIRST_PAINT_WAIT_MS);
  });
  try {
    const file = await Promise.race([load ? load() : Promise.resolve({}), waited]);
    if (file) showTranslations(language, file);
    else unavailable = language.code;
  } catch {
    // A file that fails to load leaves the English, which every text has.
    unavailable = language.code;
  } finally {
    clearTimeout(timer);
  }
}

function pseudoIsOn(): boolean {
  return readQuietly("session", PSEUDO_KEY) === "1";
}

function storedLanguage(): string | null {
  const stored = readQuietly("local", STORAGE_KEY);
  return languageOf(stored) && stored !== PSEUDO.code ? stored : null;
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

/** Whether this browser now holds the choice. */
function remember(code: string): boolean {
  storeQuietly("local", STORAGE_KEY, code);
  return readQuietly("local", STORAGE_KEY) === code;
}

// A browser that refuses storage throws on reaching it at all, not only on writing, so both stay inside the try.
function readQuietly(where: "local" | "session", key: string): string | null {
  try {
    return (where === "local" ? localStorage : sessionStorage).getItem(key);
  } catch {
    return null;
  }
}

function storeQuietly(where: "local" | "session", key: string, value: string | null): void {
  try {
    const storage = where === "local" ? localStorage : sessionStorage;
    if (value === null) storage.removeItem(key);
    else storage.setItem(key, value);
  } catch {
    // Storage refused: the choice holds for this visit.
  }
}
