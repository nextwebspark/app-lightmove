---
name: translation
description: Translate Uncava's texts into German, French and the Beta languages, or repair translations a test names. Load before adding or changing any English text a reader sees, before running npm run wording:translations, and whenever src/locales/translations.test.ts fails.
---

# Translating Uncava

English is the source; every other language is a translation of it, written by a strong model and checked by a
second, separate one. There is no human reviewer, so the checker, the tests and the people who report problems in
the product (Platform → Wording, Reported) are the review. `docs/languages.md` is how languages work in the code;
`docs/translation-style.md` is how they read; `docs/glossary.md` ("In other languages") and `docs/translation-terms.md` are the words.

## When

- **A change adds or rewords English** a reader sees: translate it, in the same PR, into every language that is not
  hidden (`Language`'s status `BETA` or `OFFERED`). `src/locales/translations.test.ts` fails until you have, and names
  the keys. A hidden language catches up in batches; it needs no translation in your PR.
- **Bringing a language up** (L6, L8): every surface, in batches by namespace.

## How

1. **The work list.** From `apps/web`:
   `npm run wording:translations -- todo --lang de [--surface web|email|report] [--prefix errors.] > /tmp/…/todo.json`.
   Each item carries the key, where it shows (page, area), its kind, length limit, the English, its arguments and,
   when the English moved, the older translation. `status` counts what each language has.
2. **Batches.** Split by namespace, at most about 150 texts each, so a translator sees a page's texts together.
3. **The translator,** one subagent per batch and language, on the strongest model available. Give it the batch JSON,
   `docs/translation-style.md`, the glossary's table, `docs/translation-terms.md`, and these rules:
   - answer one JSON object, key → translated text, for every key, nothing else;
   - keep every `{name}` exactly; never translate inside braces;
   - write a workspace word (`{unit}`, `{contact}`…) as `{mode, select, agency {…} other {…}}` where the language's
     grammar changes the noun, else keep the placeholder;
   - write a count as `{count, plural, …}` with the language's categories;
   - stay within a third longer than the English;
   - for an item with an older translation, keep what still fits and change only what the English changed.
4. **The checker,** a separate subagent per batch, given the English and the translation side by side and the same
   documents. It back-translates each text and lists: meaning widened, narrowed or lost; the wrong form of address;
   a glossary term not used; grammar broken around a placeholder; a text that reads as a machine wrote it. Legal texts
   (consent, privacy) it compares sentence by sentence. It answers corrections, key → text, and the terms the texts
   now use beyond the glossary; add the new ones to `docs/translation-terms.md`.
5. **Apply.** Merge the corrections into the translator's answer, then
   `npm run wording:translations -- apply --lang de [--surface …] answer.json`. Each text is stamped with the English
   it translates (`from`), and the file stays sorted.
6. **Check.** `npx vitest run src/locales` (the screens); the server's surfaces are held by their JUnit tests. Fix
   what they name, by a corrected text through `apply`, never by loosening a check.
7. **Commit** the language files with the change that needed them, naming the languages and namespaces.

## Traps

- A translation naming an argument the English lacks, beyond `mode`, never serves: the reader gets English.
- An apostrophe before a brace quotes it in a text with choices; French writes the typographic ’.
- The pseudo language (`?pseudo=1` in dev or e2e) shows text a catalogue misses and layouts German will break; it is
  never written to a file.
- Never translate a never-on-screen word into view, a product or vendor name, a key, or a value.
