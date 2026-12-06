# Platform wording

Platform → Wording lets Uncava's super admins refine the English people read without a release: an error, a toast,
an empty state, a page's description or help text, a dialog's explanation, a banner, a system email's paragraph,
and a confidential report's labels. Buttons, tabs, nav items, column headers, field labels, pills and placeholders
stay in code. It is a section of the platform console (`docs/platform-console.md`), above every tenant and inside
none. Mockup: `../uncava-design/PlatformWording.dc.html`.

## The model

- **Shipped text is code, and it is the default.** Each editable text is a key in a catalogue the release ships
  (`apps/api/src/main/resources/wording/*.catalogue.json`; the web one is generated from the SPA's wording modules).
  No edit means the shipped text serves. A screen never waits for an edit to draw.
- **An edit is a draft until it is published.** Drafts are seen only in the console. Publishing turns every draft into
  the next numbered release, with a note, under `WORDING_PUBLISH` and a fresh two-factor code. A release holds the full
  set of edited texts, so serving one is one read.
- **One label, `live`, names the release that serves.** Publish moves it to the new release; Roll back moves it to an
  earlier one (and Put live back to a later one), with a reason. Release 1 is the shipped wording.
- **What an edit must keep** (`WordingTextRules`): exactly the shipped text's `{placeholders}` and no stray brace;
  plain text, no `<`, `>` or invisible character; no link, web or email address the shipped text does not already
  carry (an email carries these words, so a link would be one we sent; any letters-dot-letters run counts, not a list
  of domain endings); none of the never-on-screen words (`docs/glossary.md`); within the text's limit (its kind's,
  or the catalogue's).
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
