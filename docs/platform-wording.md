# Platform wording

Platform → Wording lets Uncava's super admins refine the English people read without a release: an error, a toast,
an empty state, a page's description or help text, a dialog's explanation, a banner, a system email's paragraph,
and a confidential report's labels. Buttons, tabs, nav items, column headers, field labels, pills and placeholders
stay in code. It is a section of the platform console (`docs/platform-console.md`), above every tenant and inside
none. Mockup: `../uncava-design/PlatformWording.dc.html`.

## What is rewordable, and what is not yet

- **Screens:** the toasts, error messages and sentences components draw, about 2,000 texts in 34 page groups of the
  console (`apps/api/src/main/resources/wording/web.catalogue.json`).
- **Emails:** every sentence of a system email, 126 texts (`EmailWording`).
- **Reports:** the confidential report's labels and lines, 42 texts (`ReportLabel`).
- **Not yet:** English the rules below leave in code: a string read at module level, text split by markup, a message
  assembled from parts, the privacy and consent copy. `apps/web/src/lib/wordingRatchet.baseline.json` lists every
  file still holding such a sentence and how many; each later move lowers it, and a rise fails the test until the
  baseline is rewritten on purpose. It also counts a control's words held in an object (an option's label, a
  status's name), which the ratchet cannot tell from a sentence and which stay in code.

## The model

- **Shipped text is code, and it is the default.** Each editable text is a key in a catalogue the release ships
  (`apps/api/src/main/resources/wording/*.catalogue.json`; the web one is generated from the SPA's wording modules).
  No edit means the shipped text serves. A screen never waits for an edit to draw.
- **An edit is a draft until it is published.** Drafts are seen only in the console. Publishing turns every draft into
  the next numbered release, with a note, under `WORDING_PUBLISH` and a fresh two-factor code. A release holds the full
  set of edited texts, so serving one is one read.
- **One label, `live`, names the release that serves.** Publish moves it to the new release; Roll back moves it to an
  earlier one (and Put live back to a later one), with a reason. Release 1 is the shipped wording. A release that would
  bring in an edit today's rules refuse (a word or address banned since it was published) is not put live; one
  already serving does not hold up a roll back.
- **What an edit must keep** (`WordingTextRules`): exactly the shipped text's `{placeholders}` and no stray brace;
  plain text, no `<`, `>`, invisible character or one a Word file cannot hold; no link, web or email address the
  shipped text does not already carry (an email carries these words, so a link would be one we sent; any
  letters-dot-letters run counts, not a list of domain endings); none of the never-on-screen words
  (`docs/glossary.md`) the shipped text does not already carry, each word checked on its own; within the text's
  limit (its kind's, or the catalogue's).
- **A shipped text that changes under an edit.** The edit still serves while its placeholders match the new shipped
  text's (Shipped text changed); when they no longer match, the shipped text serves (Edit set aside). A draft written
  against an older shipped text is outdated and must be saved again before it can be published; saving the live
  edit again as it is records that it was checked against the new shipped text. A draft of a text the release no
  longer ships can be discarded, and the next publish discards it.
- **A publish locks the drafts it reads**, so a save during it waits and lands as a new draft, never deleted
  unpublished.
- **Every save, discard, publish and move is a platform audit event**, recording keys, versions and notes, never the
  text.

## How a change reaches readers

- **Server.** `core/wording`'s `Wording` holds the live release in memory (`ReloadableSnapshot`, scope `wording`).
  Publish and every label move bump the scope in their own transaction; Postgres `NOTIFY` makes each instance drop it
  within about a second, and `PlatformConfigReload.recheck()` is the 30-second backstop. Unreadable, the shipped text
  serves. Emails and reports read through `Wording.text(key, values)` when they are written.
- **Screens.** `GET /api/v1/wording` is public (the sign-in and privacy pages are read before anyone signs in) and
  answers the screens' served edits only, `{version, texts}`, with an `ETag` and `Cache-Control: no-cache`; an
  unchanged copy answers 304. With the release unreadable it answers 503, never an empty bundle, so a browser keeps
  the copy it holds. An email's or a report's text never reaches it: a catalogue entry of those kinds on the screens
  fails the boot.
- **When a reader sees it.** A screen draws an edit the next time it renders after fetching it. A page loaded after a
  publish first draws this browser's last copy, fetches the release as it loads and draws it from its next render; a
  tab already open fetches it at its next check (every five minutes while shown, and whenever it is shown again).
  Nothing is remounted, so nothing half-typed is lost. An email or a report uses it from the next one written. The
  console's own messages say exactly this.

## The screens' side (`apps/web/src/lib/wording`)

- **A wording module holds a screen's shipped text**: `defineWording(namespace, { page, area }, { entry: { kind, text } })`
  in a `wording.ts` beside the feature (the error messages are `lib/errorCodes.ts`'s, keyed by code). A component reads
  them through `useWording(module, entries)`, which draws again when an edit arrives; code outside React calls
  `module.text(entry, values)`. Placeholders are `{name}`; a workspace's own words (`{unit}`, `{contact}`, …) are
  passed in from `useWorkspaceVocabulary`, never written into the text.
- **What a screen draws**: the published edit when its placeholders match the shipped text's, else the shipped text.
  `restoreStoredWording()` applies this browser's last copy (`localStorage`, `lm.wording.v1`: public text, never a
  token) before the first paint; `WordingRefresh` revalidates at start, every five minutes and whenever the tab is
  shown again, with `If-None-Match`, and keeps what it holds on any failure.
- **A migrated screen reads `module.text(entry, values)` where it draws**, not a hook: the edits are restored before
  the first paint and refreshed at start, so a screen opened after a publish shows it, and one already open shows it
  on its next render. `useWording` is for a screen that must redraw the moment an edit arrives (the Wording console).
  Template values print as a template literal would; a JSX value that would draw nothing (`null`) is passed as `""`.
- **Moving a feature's text** is mechanical (one PR per group of features): every toast, and every sentence drawn
  inside a component. A control's words stay in code (titles, headings, labels, aria-labels, options, buttons, links,
  pills), and so do a timeline's phrases. A string read at module level is left until its constant becomes something
  read at render, since it would never see a published edit; text split by markup (`<b>`) stays where it is. A
  sentence a value completes in code (`1 person` / `{n} people`, a title or `the position`) becomes one whole text per
  case, so an editor never rewords around a word chosen in code; a count with its noun (`3 parts`) stays one
  placeholder. A message assembled from several parts in code (who was added and who was left out, a list of steps)
  stays in code until it is rewritten as whole sentences, toasts included, and no text is built from another text: an
  error's own message is drawn beside a sentence, never inside it. A screen's copy of an email the server sends (the
  consent request and privacy notice previews) stays in code, as those emails do, so a preview never says what the
  email does not.
- **The catalogue** the API reads (`apps/api/src/main/resources/wording/web.catalogue.json`) is generated from every
  wording module: `npm run wording:catalogue` in `apps/web`. `wordingCatalogue.test.ts` fails while it is stale.
- **No screen gains long hard-coded English** (`lib/wordingRatchet.test.ts`, over `.ts` and `.tsx`): a sentence of four words or more, or one
  that ends like a sentence, belongs in a wording module. Labels, placeholders, titles and buttons are out of scope and
  not counted. Counts only go down: `UPDATE_WORDING_BASELINE=1 npx vitest run src/lib/wordingRatchet.test.ts`.
## The emails' side (`core/email`)

- **`EmailWording` holds every sentence of a system email a super admin may reword**: each email's subject, heading,
  paragraphs and note, keyed `emails.<email>.<part>`, on page Emails with the email as its area.
  `email.catalogue.json` is written from it; `EmailWordingCatalogueTest` fails while it is stale
  (`UPDATE_WORDING_CATALOGUE=1` rewrites it).
- **`EmailTemplates` and the daily digest read through `EmailWords`** when they write an email, so an edit reaches the
  next one sent (`ServedEmailWords` in the app, `EmailWords.shipped()` in a unit test). A `{placeholder}` takes an
  `EmailPhrase`, so a name keeps its emphasis; the sentence's own words are escaped like any value, since an edit is
  no longer a literal written in code. A subject or a heading is one line of at most 150 characters: a line break
  typed into one is read as a space, since it would break the email's header.
- **A value whose words code chooses has one whole text per case**: `a` or `an` before a role, `1 day` or `{n} days`
  (a client secret's expiry, a failed payment's grace), a secret expired, expiring today or expiring soon, credits
  running low or nearly gone. A count with its unit is one placeholder (`{creditsLeft}` is `40 credits`, `{records}`
  is `1,204 records`), and so is the invitation's lifetime (`7 days`, `12 hours`).
- `EmailTemplatesTest` builds every email in every case it words differently, and fails on a `{placeholder}` left
  unfilled or a text no email reads.
- **Stays in code**: button labels; the frame, footer and legal lines; the privacy notice, consent request, renewal
  and confirmation emails and the outreach privacy footer (they speak for the firm, are versioned with
  `ConsentWording.VERSION`, and the screens preview them word for word); the sub-processor notice (the contract's
  notice to a workspace, #1491); the digest's assembled lines (its summary, section titles, rows and counts); the
  units counts are given in (`credit`, `record`, `file`, `day`, `hour`); "there" for a reader with no first name;
  and the names that stand in for a missing one (`A colleague`, `an executive`).

## The console

- **Platform → Wording** (`features/platform/wording`): the grid (search, Page, Kind, All · Edited · Drafts · Shipped text
  changed, Screens · Emails · Reports), the editor drawer (an email's text previewed in its frame with a sample
  reader's details), Review and publish, and Releases. Publishing and moving a
  release go through `PlatformStepUp` like every high-impact platform act.

## The reports' side (`confidentialreport`)

- **`ReportLabel` holds every label and line of a confidential report a super admin may reword**: the Standard
  template's headings, page header and footer, a candidate's detail rows, the package's lines, the competencies' intro
  and share, the notice (one text with a client, one without) and an uploaded template's "Not disclosed". Keys are
  `reports.<area>.<label>` on page Confidential reports, each with its own limit (40 characters for a row or a cell,
  80 for a heading, 300 for a sentence), since a long label breaks every report's layout; `report.catalogue.json` is
  written from it and `ReportLabelCatalogueTest` fails while it is stale (`UPDATE_WORDING_CATALOGUE=1` rewrites it).
- **A label the Standard template holds is reworded where the template is drawn** (`StandardReportTemplate`'s
  `branded` and the starting point an admin downloads): a text run whose words, past its section tags, are the shipped
  label is replaced and its tags kept (`{positionTitle}` is `{{position.title}}`). Nothing edited, the template is the
  shipped file byte for byte, and a test holds every such label to be a whole run of it, every copy reworded. A tagged
  upload is checked against the shipped tags (`shipped()`). A starting point downloaded before an edit keeps the
  headings it was downloaded with.
- **The rest are filled in through `ReportLabels`** as a report is drawn (`ServedReportLabels` in the app,
  `ReportLabels.shipped()` in a unit test): into the Standard template and an upload tagged as it is (detail rows,
  package lines, the competencies' intro and share, the notice), and "Not disclosed" into an uploaded template's
  sensitive fields. A detail is found by its field, never by its label, so a reworded label never loses its value.
- **Stays in code**: the credit line ("Prepared with Uncava"), "Page n of m", the workspace's words ("Business unit" /
  "Client", `ReportWording`) and the file's properties. An uploaded template's own words, headings included, are the
  workspace's and are never reworded.

## Routes

All under `/api/v1/platform/wording`; `PlatformRouteGate` answers everyone without a platform action 404.

| Method and path | Guard | What |
|---|---|---|
| `GET /entries` | `WORDING_MANAGE` | Every catalogued text: shipped, live and served text, status, placeholders, limit, draft, last change |
| `GET /entries/{key}/history` | `WORDING_MANAGE` | Each release that changed the text, newest first |
| `PUT /drafts/{key}` | `WORDING_MANAGE` | Save a draft (`text` null puts the shipped text back) |
| `DELETE /drafts/{key}` | `WORDING_MANAGE` | Discard a draft (204 for a text the release no longer ships) |
| `GET /releases`, `GET /releases/{version}` | `WORDING_MANAGE` | The releases, and one with its changes |
| `POST /releases` | `WORDING_PUBLISH` + fresh code | Publish every draft as the next release |
| `PUT /live` | `WORDING_PUBLISH` + fresh code | Serve another release (roll back or forward) |

Tables: `docs/architecture/database.md` (V280). Validation: `docs/validation-matrix.md` (Platform console).
