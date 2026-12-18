# Translation style

How Uncava reads in German and French (and, as Beta, Spanish, Italian, Dutch, Polish and Portuguese). Every
translation follows this page, the glossary's language columns (`docs/glossary.md`, "In other languages") and the
terms settled since (`docs/translation-terms.md`). The `translation` skill writes them;
`src/locales/translations.test.ts` checks what a machine can.

## Who reads it

Consultants and admins at executive-search firms and in-house talent teams, and the senior executives they contact.
Write as a careful colleague would: plain, calm, exact, never chatty. A screen's text is short; keep it so.

## Form of address

- **German:** "Sie", with "Ihr", "Ihnen" capitalised. Never "du", "dich", "dein".
- **French:** "vous". Never "tu", "toi", "ton".
- **Beta languages:** the formal register business software uses in that language (Spanish "usted", Italian "Lei",
  Dutch "u", Polish and Portuguese an impersonal or formal form). Never the familiar one.

## Neutral wording

Prefer a word that names no gender: "Person", "Team", "Mitglieder", "die Leitung"; "personne", "membre", "équipe".
Where a role noun has no neutral form, use the plain noun: German **"Kandidaten"**, French **"candidats"**. Never a
gender star, colon, underscore or capital I ("Kandidat:innen"), and never the French middle dot ("candidat·e·s").

## Words

- Use the glossary's word for every term it lists, in every text. A term the glossary lacks is decided once and added
  to it in the same change.
- Uncava, Microsoft, Google, LinkedIn, Recall and other names stay as written. A never-on-screen word stays off screen
  in every language.
- English loanwords only where the trade uses them (German: Workspace, Pipeline, Shortlist, Dashboard, Lead;
  French: pipeline). Otherwise the language's own word.
- German: "E-Mail", compound nouns written together or hyphenated as the Duden has them, "bitte" sparingly.
- French: "e-mail", the typographic apostrophe (’), « guillemets », and a no-break space before ? ! : ; and inside
  « ».

## Sentences

- Sentence case as the language writes it (German capitalises its nouns). No exclamation marks.
- Each kind keeps its job: an error says what happened and what to do; a toast says what was done, briefly; an empty
  state says why it is empty and what fills it; a dialog asks one question.
- Keep within a third longer than the English, or twenty characters more for a short text. A button's or a label's
  text stays as short as the English's.
- Write no date, number or currency into a text: they arrive as values, formatted for the reader.

## Placeholders and choices

- Keep every `{name}` exactly as written, and never translate what is inside braces. Move it where the sentence needs
  it.
- A workspace word (`{unit}`, `{unitLower}`, `{contact}`, `{contacts}`…) may be written as a choice by the workspace's
  mode where German or French grammar changes the noun: `{mode, select, agency {den Mandanten} other {den
  Geschäftsbereich}}`. Agency is the firm searching for clients; other is the in-house team.
- A count is `{count, plural, one {…} other {…}}`, with every category the language's numbers fall into (German and
  French: one, other; Polish: one, few, many, other). `#` is the number.
- An apostrophe directly before a brace quotes it in a message with choices; write the French typographic ’ instead.

## Legal texts

Consent and privacy texts carry legal meaning. Translate meaning, sentence by sentence: what is stored, for how long,
for whom, and what the person may do. Never widen or narrow it ("consider you for a position" is not "put you forward
for a position"). The checker compares these sentence by sentence.
