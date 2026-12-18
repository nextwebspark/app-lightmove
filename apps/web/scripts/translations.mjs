#!/usr/bin/env node
// The translation files' work list and their writer, for the `translation` skill (.claude/skills/translation).
//
//   node scripts/translations.mjs status
//   node scripts/translations.mjs todo --lang de [--surface web|email|report] [--prefix errors.]
//   node scripts/translations.mjs apply --lang de [--surface web|email|report] translated.json
//
// `todo` prints, as JSON, every English text the language lacks or translated from older English: what a translator
// needs to know about it. `apply` merges `{key: text}` into the language's file, stamping each with the English it
// translates, and keeps the file sorted. The checks are the tests': src/locales/translations.test.ts.
import { parse, TYPE } from "@formatjs/icu-messageformat-parser";
import { createHash } from "node:crypto";
import { existsSync, readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const web = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const wording = resolve(web, "../api/src/main/resources/wording");

const SURFACES = {
  web: { catalogue: resolve(wording, "web.catalogue.json"), file: (lang) => resolve(web, `src/locales/${lang}.json`) },
  email: { catalogue: resolve(wording, "email.catalogue.json"), file: (lang) => resolve(wording, `${lang}/email.json`) },
  report: { catalogue: resolve(wording, "report.catalogue.json"), file: (lang) => resolve(wording, `${lang}/report.json`) },
};
const LANGUAGES = ["de", "fr", "es", "it", "nl", "pl", "pt"];

const [command, ...rest] = process.argv.slice(2);
const option = (name) => {
  const at = rest.indexOf(`--${name}`);
  return at >= 0 ? rest[at + 1] : undefined;
};
const positional = rest.filter((arg, index) => !arg.startsWith("--") && !rest[index - 1]?.startsWith("--"));

const fromOf = (english) => createHash("sha256").update(english, "utf8").digest("hex").slice(0, 12);
const readJson = (path, fallback) => (existsSync(path) ? JSON.parse(readFileSync(path, "utf8")) : fallback);
// A plain text's braces are its arguments; one with a plural or a select is read by the ICU parser, nested ones included.
const argumentsOf = (text) => {
  const plain = () => [...new Set([...text.matchAll(/\{([A-Za-z][A-Za-z0-9]*)\}/g)].map((match) => match[1]))].sort();
  if (!/\{\s*[A-Za-z][A-Za-z0-9]*\s*,/.test(text)) return plain();
  const names = new Set();
  const walk = (elements) =>
    elements.forEach((element) => {
      if ([TYPE.argument, TYPE.plural, TYPE.select].includes(element.type)) names.add(element.value);
      if (element.options) Object.values(element.options).forEach((option) => walk(option.value));
    });
  try {
    walk(parse(text, { ignoreTag: true }));
  } catch {
    return plain();
  }
  return [...names].sort();
};

function work(surface, lang) {
  const catalogue = readJson(SURFACES[surface].catalogue, { entries: [] }).entries;
  const translated = readJson(SURFACES[surface].file(lang), {});
  return catalogue
    .filter((entry) => !translated[entry.key] || translated[entry.key].from !== fromOf(entry.text))
    .map((entry) => ({
      key: entry.key,
      page: entry.page,
      area: entry.area,
      kind: entry.kind,
      maxLength: entry.maxLength,
      english: entry.text,
      arguments: argumentsOf(entry.text),
      ...(translated[entry.key] ? { translatedFromOlderEnglish: translated[entry.key].text } : {}),
    }));
}

if (command === "status") {
  for (const surface of Object.keys(SURFACES)) {
    const total = readJson(SURFACES[surface].catalogue, { entries: [] }).entries.length;
    const line = LANGUAGES.map((lang) => `${lang} ${total - work(surface, lang).length}/${total}`).join("  ");
    console.log(`${surface.padEnd(7)}${line}`);
  }
} else if (command === "todo") {
  const lang = option("lang");
  const surface = option("surface") ?? "web";
  if (!LANGUAGES.includes(lang) || !SURFACES[surface]) throw new Error("todo --lang <de|fr|…> [--surface web|email|report]");
  const prefix = option("prefix") ?? "";
  console.log(JSON.stringify(work(surface, lang).filter((entry) => entry.key.startsWith(prefix)), null, 2));
} else if (command === "apply") {
  const lang = option("lang");
  const surface = option("surface") ?? "web";
  if (!LANGUAGES.includes(lang) || !SURFACES[surface] || positional.length !== 1) {
    throw new Error("apply --lang <de|fr|…> [--surface web|email|report] <translated.json>");
  }
  const english = new Map(readJson(SURFACES[surface].catalogue, { entries: [] }).entries.map((entry) => [entry.key, entry.text]));
  const incoming = readJson(resolve(positional[0]), {});
  const target = SURFACES[surface].file(lang);
  const file = readJson(target, {});
  for (const [key, text] of Object.entries(incoming)) {
    if (!english.has(key)) throw new Error(`No English text has the key ${key}`);
    file[key] = { text, from: fromOf(english.get(key)) };
  }
  const sorted = Object.fromEntries(Object.entries(file).sort(([a], [b]) => a.localeCompare(b)));
  mkdirSync(dirname(target), { recursive: true });
  writeFileSync(target, `${JSON.stringify(sorted, null, 2)}\n`);
  console.log(`${Object.keys(incoming).length} written to ${target}`);
} else {
  throw new Error("status | todo | apply");
}
