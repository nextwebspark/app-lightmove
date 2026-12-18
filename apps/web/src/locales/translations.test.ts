import { parse, TYPE, type MessageFormatElement } from "@formatjs/icu-messageformat-parser";
import { describe, expect, it } from "vitest";
import writtenCatalogue from "../../../api/src/main/resources/wording/web.catalogue.json?raw";
import { vocabularyFor } from "../features/workspace/lib/vocabulary";
import { LANGUAGES, type LanguageSpec } from "../lib/language/languages";
import type { TranslationFile } from "../lib/language/languageStore";
import { hasStrayBrace, placeholdersOf, quotesSyntax, readingOf, WORKSPACE_MODE } from "../lib/wording/wording";
import { NEVER_ON_SCREEN } from "../lib/wording/neverOnScreen";

/**
 * Every translation of the screens' texts (`src/locales/<language>.json`), against the English catalogue. A language
 * offered or in Beta must be complete and current; one still hidden only has to be right where it is written. The
 * `translation` skill writes and repairs these files.
 */

interface CatalogueEntry {
  key: string;
  kind: string;
  text: string;
  maxLength?: number;
}

const files = import.meta.glob<TranslationFile>("./*.json", { eager: true, import: "default" });
const catalogue = new Map(
  (JSON.parse(writtenCatalogue) as { entries: CatalogueEntry[] }).entries.map((entry) => [entry.key, entry]),
);

/** The server's `WordingKind` limits; a translation may run a third past the English's limit, never further. */
const KIND_LIMITS: Readonly<Record<string, number>> = {
  error: 300, toast: 200, "empty-state": 300, description: 600, help: 600, dialog: 600, banner: 300,
};
const EXPANSION = 1.35;

/** A workspace word may give way to a `{mode, select, …}`, since German and French nouns change with grammar. */
const WORKSPACE_WORDS = new Set([...Object.keys(vocabularyFor("COMPANY")), ...Object.keys(vocabularyFor("AGENCY"))]);

/** Each language's own form of address is "Sie" or "vous"; a familiar form in one text breaks the whole product's. */
const FAMILIAR: Readonly<Record<string, RegExp>> = {
  de: /(?<!\p{L})(du|dich|dir|dein|deine|deinen|deinem|deiner|deines)(?!\p{L})/iu,
  fr: /(?<!\p{L})(tu|toi|ton|ta|tes)(?!\p{L})/iu,
};

/** Terms the glossary fixes: where the English says one, the translation says its word. */
const GLOSSARY: readonly { english: RegExp; translated: Readonly<Record<string, RegExp>> }[] = [
  { english: /\bcandidates?\b/i, translated: { de: /kandidat/i, fr: /candidat/i } },
];

/** Texts a language writes as English does, a word that is the same in both. */
const SAME_AS_ENGLISH: Readonly<Record<string, ReadonlySet<string>>> = {};

const hashes = new Map<string, string>();

async function fromOf(english: string): Promise<string> {
  let hash = hashes.get(english);
  if (!hash) {
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(english));
    hash = [...new Uint8Array(digest)].map((byte) => byte.toString(16).padStart(2, "0")).join("").slice(0, 12);
    hashes.set(english, hash);
  }
  return hash;
}

function languageOfFile(path: string): LanguageSpec | undefined {
  const code = path.replace(/^\.\//, "").replace(/\.json$/, "");
  return LANGUAGES.find((language) => language.code === code);
}

/** The categories any count from 0 to 1000 falls into: the ones a translation's plural has to choose words for. */
function pluralCategoriesOf(locale: string): Set<string> {
  const rules = new Intl.PluralRules(locale);
  return new Set(Array.from({ length: 1001 }, (_, count) => rules.select(count)));
}

function pluralsOf(elements: MessageFormatElement[]): { options: string[] }[] {
  return elements.flatMap((element) => {
    if (element.type !== TYPE.plural && element.type !== TYPE.select) return [];
    const nested = Object.values(element.options).flatMap((option) => pluralsOf(option.value));
    return element.type === TYPE.plural ? [{ options: Object.keys(element.options) }, ...nested] : nested;
  });
}

function problemsOf(language: LanguageSpec, key: string, text: string): string[] {
  const english = catalogue.get(key);
  if (!english) return ["no English text has this key"];
  const problems: string[] = [];
  if (hasStrayBrace(text) && !readingOf(text)?.choosesWords && !hasStrayBrace(english.text)) {
    problems.push("its braces are no message");
  }
  const englishArguments = new Set(placeholdersOf(english.text));
  const translatedArguments = new Set(placeholdersOf(text));
  for (const name of translatedArguments) {
    if (!englishArguments.has(name) && name !== WORKSPACE_MODE) problems.push(`{${name}} is not the English's`);
  }
  for (const name of englishArguments) {
    if (!translatedArguments.has(name) && !WORKSPACE_WORDS.has(name)) problems.push(`{${name}} is missing`);
  }
  if (readingOf(text)?.choosesWords && quotesSyntax(text)) problems.push("a straight apostrophe quotes away a brace");
  if (readingOf(text)?.choosesWords) {
    const needed = pluralCategoriesOf(language.formatLocale);
    for (const plural of pluralsOf(parse(text, { ignoreTag: true }))) {
      const missing = [...needed].filter((category) => !plural.options.includes(category));
      if (missing.length > 0) problems.push(`a plural lacks ${missing.join(", ")}`);
    }
  }
  const limit = Math.ceil(Math.max(english.maxLength ?? KIND_LIMITS[english.kind] ?? 600, english.text.length) * EXPANSION);
  if (text.length > limit) problems.push(`${text.length} characters, past ${limit}`);
  for (const { word, caseSensitive } of NEVER_ON_SCREEN) {
    const pattern = new RegExp(`\\b${word}\\b`, caseSensitive ? "" : "i");
    if (pattern.test(text) && !pattern.test(english.text)) problems.push(`"${word}" can't appear on screen`);
  }
  if (FAMILIAR[language.code]?.test(text)) problems.push("uses the familiar form of address");
  for (const term of GLOSSARY) {
    const wanted = term.translated[language.code];
    if (wanted && term.english.test(english.text) && !wanted.test(text)) problems.push(`misses the glossary's ${wanted}`);
  }
  const words = english.text.match(/[A-Za-z]{2,}/g) ?? [];
  if (text === english.text && words.length >= 2 && !SAME_AS_ENGLISH[language.code]?.has(key)) {
    problems.push("is the English, untranslated");
  }
  return problems;
}

describe("the screens' translations", () => {
  it("are each in a language Uncava has", () => {
    expect(Object.keys(files).filter((path) => !languageOfFile(path))).toEqual([]);
  });

  for (const [path, file] of Object.entries(files)) {
    const language = languageOfFile(path);
    if (!language) continue;

    it(`${language.code}: every text is a translation the screens can serve`, async () => {
      const problems: string[] = [];
      for (const [key, translation] of Object.entries(file)) {
        if (!/^[0-9a-f]{12}$/.test(translation.from)) problems.push(`${key}: its "from" is no hash`);
        problemsOf(language, key, translation.text).forEach((problem) => problems.push(`${key}: ${problem}`));
      }
      expect(problems, "Fix each with the translation skill (.claude/skills/translation)").toEqual([]);
    });

    if (language.status === "HIDDEN") continue;

    it(`${language.code}: every English text is translated, from the English as it is now`, async () => {
      const missing: string[] = [];
      const outdated: string[] = [];
      for (const entry of catalogue.values()) {
        const translation = file[entry.key];
        if (!translation) missing.push(entry.key);
        else if (translation.from !== (await fromOf(entry.text))) outdated.push(entry.key);
      }
      expect(
        { missing, outdated },
        `Translate them: npm run wording:translations -- todo --lang ${language.code}, then the translation skill`,
      ).toEqual({ missing: [], outdated: [] });
    });
  }
});
