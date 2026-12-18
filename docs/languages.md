# Languages

Uncava speaks English, and is being translated into German and French first, then Spanish, Italian, Dutch, Polish and
Portuguese as Beta languages. English is the source: every other language is a translation of it, and a text with no
translation reads in English.

## Which languages exist

`Language` (`common/language/constant`) is the list, each with its code, its own name ("Deutsch"), the region whose
dates, numbers and plural rules it follows (`de-DE`), and a status:

- **Hidden:** still being translated. It can be picked only where `lightmove.languages.show-hidden` is on, which
  `npm run dev`, the tests and e2e turn on.
- **Beta:** offered, translated by AI and marked "Beta" wherever it is picked.
- **Offered:** fully offered.

Adding a language is a constant there, its catalogue files and a glossary column; no other code. Arabic is not on it
until right-to-left layouts exist; an `ar` stored by the earlier picker reads as not chosen.

`GET /api/v1/languages` (public, since the sign-in pages offer a language) answers the languages shown in the
deployment, English first.

## Which language a person reads

- **A member:** their own choice (Settings → Profile), else their workspace's (Settings → General, an admin's), else
  English. `LanguagePreferenceService` is the one place that order lives; `/me` carries the result as
  `language {effective, own, workspace}`, as it carries `dateTime`.
- **Before sign-in:** the browser's languages, matched to the shown ones; the page's switcher overrides that.
- **A screen's request:** the SPA sends `Accept-Language` with the language it shows, and `Languages.fromAcceptLanguage`
  reads it.
- **An email:** its recipient's language, resolved when it is sent, never the sender's.

A stored code naming no language shown in the deployment reads as not chosen, so a language can be hidden again without
anyone being stranded in it. Language and formats are separate settings: dates and times follow Date and time.

## Texts are ICU messages

A text with nothing but `{name}` placeholders is filled exactly as it always was. A text that needs more is an ICU
message (`WordingMessages`, ICU4J on the server), where three more things are allowed:

- `{count, plural, one {…} other {…}}`, where each language brings its own plural categories (Polish needs `one`, `few`,
  `many` and `other`);
- `{mode, select, agency {…} other {…}}`, so a translation can choose a noun by the workspace's mode where German or
  French grammar changes the word (`Wording.WORKSPACE_MODE`);
- an apostrophe quotes only before a brace, so "didn't" stays as written and `'{{'` writes a literal brace.

Numbered arguments and other formats (`number`, `date`) are refused: a value arrives already formatted. An edit in
Platform → Wording stays plain until every surface formats ICU, and a translation whose values do not fit (a plural
given no number) gives way to the English.

## Translations

English ships compiled in, as before. A translation lives beside it, one file per language and surface: on the server
`wording/<language>/*.json`, key → `{text, from}`, where `from` is the first twelve characters of the SHA-256 of the
English it was translated from (`WordingTranslation`).

`Wording.text(key, language)` serves a translation while it parses and names no argument the English lacks beyond
`mode`; otherwise, or with none, the English serves. A translation of older English still serves, and the checks list it
as outdated.
