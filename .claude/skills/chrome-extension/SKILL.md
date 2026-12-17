---
name: chrome-extension
description: LightMove Capture — the Chrome extension in apps/extension. Manifest V3 architecture, the three execution contexts and what may live in each, how the extension authenticates without touching the SPA's session cookie, how page extractors are written and tested, and the traps this build already fell into. Load before any work under apps/extension, on the extension's endpoints under /api/v1/auth/extension, or on the SPA's /extension/connect route.
---

# LightMove Capture — the Chrome extension

`apps/extension` is a Manifest V3 browser action: a **side panel** (not a popup — it stays open while
the consultant moves between profiles, and follows the active tab) that reads whatever the page a
consultant is standing on is about — a company or a person — and writes it into a mandate. A company
lands in its universe; a person lands in its people, mapped to one
of its triaged companies when the mandate already holds their employer under that name.
`../uncava-design/Extension.dc.html` (separate repo) is the design source of truth — read the
relevant state before building a screen, the same rule the web app follows.

It is a **client of the existing API**, not a second backend. It adds no table, no RBAC action and no
stage, and it sends a strict *subset* of the fields the web app's own forms send. The one read added for it is
the pair of "already held?" lookups — staff-only, answering 204 when the position holds nothing there:

| What | Endpoint | The manual surface it mirrors |
|---|---|---|
| The position bar | `GET /projects` (live ones; `team` for @mentions, `clientLogoUrl`) | — |
| Already on the position? | `GET /projects/{id}/candidates/held?linkedinUrl=`, `GET /projects/{id}/triage/held?linkedinUrl=&name=` | — |
| The status picker | `GET /workspace/pipeline` | `StatusPicker` |
| A company | `POST /projects/{id}/triage/capture` (always `inUniverse`) | `CompanyFactsForm` |
| A person | `POST /projects/{id}/candidates` | `CandidateDrawer` |
| A status change | `PATCH /projects/{id}/candidates/{candidateId}` | the drawer's status |
| Notes | `…/candidates/{id}/notes[…]`, `…/triage/{id}/notes[…]` | the drawers' Notes tabs |
| Tags | `GET|POST /candidate-tags`, `PUT|DELETE /candidates/{personId}/tags/{tagId}` | the Candidates page's tags |
| The photo | `GET /projects/{id}/candidates/{candidateId}/photo` (as a data URL, through the worker) | the drawer's header |
| Undo | `DELETE` on either row (and the note the capture filed, put back if the row stays); a person's with `?withFiledCompany=true`, taking the company filed for them while nobody has worked it; a refusal is shown on the record | the Companies grid's own remove |

**A field the popup captures must already be a field the manual form captures.** Adding one is a change
to both surfaces and a story of its own — never something the extension grows alone, or the two ways
into the same table stop agreeing about what a company is.

Every authorisation decision is the one `@projectAuthorizer` was already making.

**Before adding anything server-side for the extension, check whether it is already there.** It very
likely is — a capture is `source: "extension"` on an endpoint that also serves rows typed in by hand,
and the provenance is the only difference. The one thing the extension genuinely needed and did not
have is its own session; that is the pairing flow below.

## Three contexts, and what may live in each

MV3 splits an extension across three JavaScript worlds that share no memory. `src/` is grouped by that
split rather than by file type, so a file's folder says which world it runs in — the first thing anyone
reading it needs to know.

| Folder | Runs as | May hold | Must never hold |
|---|---|---|---|
| `src/background/` | the service worker | the session token, network calls, cross-context messaging | anything assumed to survive between events |
| `src/content/` | injected into a page, sharing its origin | DOM reading, the pairing bridge | the session token, or trust in anything the page says |
| `src/popup/` | a document that dies on close | React, user state for one capture | the session token, long-lived caches |

**The service worker is not persistent.** Chrome kills it between events and restarts it on the next
one, so in-memory state does not survive and every listener must be registered at the **top level** of
the module. A listener registered inside a callback is registered *after* the event that woke the worker
has already been dispatched, and the message is silently lost. Anything that must outlive an event goes
to `chrome.storage`.

**The token lives in the service worker's `chrome.storage.local`, and nowhere else.** A content script
shares an origin with a page that may be hostile; the popup is destroyed on every close. The popup asks
the worker for data over `chrome.runtime.sendMessage` and never holds the credential itself.

## Authentication: pairing, never the SPA's cookie

The handoff describes the popup "reusing the `app.lightmove.io` session cookie". **Do not implement that.**
The refresh cookie is `httpOnly` + `Secure` + `SameSite=Strict`, host-only, and scoped to `/api/v1/auth`;
`lightmove-domain` explains that the SPA and API are one origin precisely so it can stay that way. An
extension is a different origin, and making the cookie reachable from one means weakening every attribute
that protects it.

Instead the extension is **paired**, which looks identical to the user (the popup's button opens the app
in a tab; there is still no in-popup login):

1. The popup opens `<app>/extension/connect`.
2. That SPA route, already signed in, calls `POST /api/v1/auth/extension/tokens` with its in-memory
   access token. The server mints a refresh token through the **existing** `app_lm_refresh_token` family
   machinery — same rotation, same reuse detection, same revocation — and returns it in the response body.
3. The page hands it to this extension with `chrome.runtime.sendMessage(EXTENSION_ID, …)`, permitted by
   the manifest's `externally_connectable` and accepted by the worker only from the workspace origin.
4. The worker exchanges it at `POST /api/v1/auth/extension/refresh` for access tokens from then on.

**Address the handover, never broadcast it.** `window.postMessage` to the page's own window is
delivered to every listener in that frame, and a content script's isolated world does *not* isolate it
from those events — so any other extension the consultant has installed with a broad content script
reads the refresh token straight off the page. This build shipped that mistake in review and it was
caught there. The extension id is not a secret: the manifest pins it and `application.yml` already
names it in the CORS allow-list.

Consequences worth keeping in mind:

- The extension session is a real row in the refresh-token table, so it appears in Settings → Active
  sessions and the user can revoke it from the web. That is the point.
- `/auth/extension/refresh` carries its credential in the **body**, not a cookie, so CSRF is structurally
  impossible and it is correctly listed in `SecurityConfig`'s CSRF exemptions. Do not "fix" that by
  adding a CSRF token — there is no cookie for a cross-site page to cause the browser to attach.
- Rotation applies. If a rotation response is lost the stored token is stale, the next exchange looks
  like replay, and the family is revoked — the user re-pairs. Same trade the SPA makes; don't disable
  rotation to avoid it.
- A token may only be redeemed by the client its family was opened for — a web session's refresh token
  is refused at `/auth/extension/refresh`, so a cookie-only credential cannot be laundered into a
  body-carried one.
- The extension is paired into **the workspace the web session is in** (the principal's `wsId` at
  `/auth/extension/tokens`), and its family keeps that workspace afterwards: a user in several
  workspaces who switches the web app moves nothing here. Re-pairing at `/extension/connect` does.
  Nor does a removal: unlike a web refresh, `/auth/extension/refresh` never falls through to another
  workspace, so a session whose membership ended carries no `wsId` until it is re-paired.
  `lastProjectId` in the extension's storage is therefore per pairing, never per web session.

## Permissions: least privilege, checked at review

- **The panel is scoped to LinkedIn in the browser, not just in the UI.** Per-tab
  `sidePanel.setOptions({ tabId, enabled })` from `tabs.onUpdated`, plus `chrome.action.disable(tabId)`
  so a click that cannot open a panel is visibly unavailable rather than silently dead. Three traps,
  all of which shipped once: the manifest must have **no `side_panel` key**, because a `default_path`
  is a *global* panel that per-tab `enabled: false` does not override; every per-tab **enable must name
  the path** (`SIDE_PANEL_PATH`), or the tab is enabled and points at nothing; and tabs must be judged
  on `onInstalled`, at worker start, **and on `onActivated`**, since `onUpdated` only fires on a change
  and an unjudged tab now has nothing to fall back on. Chrome hides rather than closes, and restores
  the panel on returning to a tab where it was open — so this costs nothing of the panel following a
  consultant profile to profile. It adds no permission and guards nothing: `host_permissions` already
  made every other site unreadable.
- `host_permissions` covers the app origin and `*://*.linkedin.com/*` — the one site the plugin
  reads, standing so the panel follows profile-to-profile moves with no grant prompt. **Nothing
  else**: no `activeTab`, no `optional_host_permissions`, no content scripts, never `<all_urls>`.
  A non-LinkedIn page gets the `LINKEDIN_ONLY` message and an "Open LightMove" button, not a read.
- Every entry in the manifest carries a comment naming the feature that needs it. An unexplained
  permission is a review failure — it is also what gets an extension rejected from the store.
- **No remote code.** Everything is bundled and the CSP stays at the MV3 default. This is store policy,
  not taste.

## What a capture reads: a name and a URL, deliberately nothing more

V1 captures **`fullName` + `linkedinUrl`** for a person and **`companyName` + `linkedinUrl`** for a
company — the URLs sent silently with the save, never shown in the panel. The
reason is the whole story: the signed-in 2025 LinkedIn layout renders no `h1`, hashes every class
name per deploy, serves no OpenGraph or JSON-LD, and lazy-mounts Experience on scroll — every
attempt to read richer fields (career, title, employer, and LinkedIn's Voyager JSON API) shipped
flaky and was **removed**. This matches the mature tools (Clockwork, Lusha): capture who/where in
the extension, enrich server-side later. Do not re-grow page-side field extraction; a new captured
field is an enrichment story, not an extractor.

A person capture also carries a **status**, **tags** and a **note**, all *chosen rather than read*, so they grow no
extractor and break nothing above. The status is the paired workspace's own pipeline (`GET /workspace/pipeline`,
`domain/pipelineStatus.ts`, `StatusPicker`): live stages and statuses, a way out marked Out of process, the starting
status preselected but **not sent** until the consultant picks another, so the server applies the workspace's own.
A picked status since retired comes back `PIPELINE_STATUS_RETIRED`. Tags are the workspace's catalog, created by
typing a new name, put on the person after the row is filed. A company goes **into the universe only** — shortlisting
and declining are decisions made on the Companies screen with the universe in view.

**The position is the panel's context** (`PositionBar`): only the positions `GET /projects` marks `viewerCanWork`
(staff browse every mandate, but a save needs a seat or a workspace admin), chosen at the top before anything else, searched by title
or client, the last three used first (`RECENT_PROJECTS_KEY`), archived positions never offered. Every page and every
change of position asks the held lookups first (`useHeldRecord`): a match opens the **record** — who filed them and
when, the photo (a data URL the worker fetched, since the panel cannot send the bearer token an `<img>` would need),
the employer's or company's logo, the status to change, the tags, and the position's notes with a composer for the
next one — never a form whose save would be refused. A save refused `CANDIDATE_ALREADY_MAPPED` or
`TRIAGE_COMPANY_ALREADY_HELD` (a match by email or name the lookup cannot see) asks again and opens what it finds.
A fresh filing opens the same record with Undo, and reads it again every 5 s for a minute while research lands.
Person or company is decided by the address alone — there are no tabs to correct it.

**Notes are written through the notes routes, never the door's `note`**: the door files plain text, and the panel
writes the web app's Markdown with its kind, its scope and its mentions. The capture files the row, then the note,
then each tag (`useCaptureSequence`); a note or tag that fails leaves the row filed and hands the words back to the
record's composer. The editor is **a copy of `apps/web/src/features/notes`** under `popup/notes/` (Tiptap, the same
pinned versions), each file headed with its original — change one, change both. The panel's differences: Expand opens
`PanelSheet` (the whole panel) rather than a modal, the editor is always framed under its toolbar band, and the toolbar
is 2px narrower a button so it holds one line at 400px. A note's kind is drawn by `NoteKindMark` — LinkedIn by the
network's own white bug (`public/brand`), never a stroke glyph, as apps/web's `NetworkMark` rules. A new note opens as
a LinkedIn note (`DEFAULT_NOTE_KIND`, the panel's own, not the web's) — the panel sits on LinkedIn.

How the two fields are read (`background/activePage.ts:readActivePage`, no scrolling):

- On `linkedin.com/in/<slug>` and `/company/<slug>` the URL decides the subject and the captured
  `linkedinUrl` is **built from the address-bar slug** (`content/pageReader/linkedInUrls.ts`) —
  never read off the page, so it survives a DOM that yields nothing.
- The name comes from the injected page reader: the `h1` fallback chain where a layout still renders
  one, else the tab title — `"(3) Name - Headline - Employer | LinkedIn"` — which every layout so
  far carries. A missing name is not an error: the read returns the URL with an empty name and the
  consultant types it (`canSave` gates on the name anyway).
- **The read is repeated until the page catches up with its address, and that is not optional.**
  LinkedIn navigates with `pushState`: `tab.url` and `document.location` flip to the new profile at
  the same instant, while the DOM and the tab title still describe the previous one. So a predicate
  comparing one address to another catches nothing — the address is not what lags — and a single read
  taken mid-navigation puts the previous person's name above the Save button. `pageSettleEvidence.ts`
  asks whether anything about the *content* says it belongs elsewhere (a `canonical` naming another
  slug; the same name *under the same tab title* that was read at a different page — a namesake's page has its own title), and `activePage.ts` re-injects on a 150ms
  grid for ~3s while it does. Past the deadline the name comes back **empty** rather than wrong.
  A page-supplied value is only ever evidence *against* a read — it can make one wait, never make one
  trusted.
- The last confident read is kept per tab in `chrome.storage.session` (`LAST_READ_KEY`). It is the
  only evidence available on the signed-in layout, which declares no `canonical` at all — and it is
  written only for a *settled* read, because recording a blank would let the next read fall through
  to "nothing against it" and hand the stale name straight back.
- **The panel keys its read on the page, never on the address** (`pageKeyOf` → `person:<slug>` /
  `company:<slug>`). That identity is what makes `useActivePage` correct without a mask: a new page
  has no cache entry, so the previous profile is gone on the same render as the navigation, and an
  answer for the page just left resolves into an entry nothing renders. It is also why a `?trk=` or
  a `/details/experience` detour does not reseed a form someone is typing in. The raw address stays
  as `sourceUrl` — provenance, sent with the capture, not identity.
- **The panel reads its own window, never the focused one.** It asks `chrome.windows.getCurrent()` once, sends that
  `windowId` with `readActivePage`/`activePageKey` (the worker's `tabToRead` then reads that window's active tab), and
  ignores `tabs.onActivated`/`onUpdated` from other windows. Both shipped unscoped: a tab switched in a second window
  remounted the form here — the note being typed gone — and that window's LinkedIn profile took this panel over.
- The extension makes **no request of its own against LinkedIn**, ever — no Voyager calls, no
  interception, no declared `content_scripts`. That restraint is what keeps a real account safe.
- Off LinkedIn there is no read at all: the worker answers `LINKEDIN_ONLY` and the panel shows the
  message with an "Open LightMove" button (the selected mandate's Companies page, else the projects
  list). A LinkedIn page that names nobody — feed, search, jobs — answers `PAGE_NOT_READABLE`.

## Page extractors

One bundle is injected, and its entry is `readPageSubject.ts` — it runs both LinkedIn extractors and
classifies by URL alone (`/in/` → person, `/company/` → company, else unknown). "Re-scan" re-runs the
whole thing.

**The detected name is locked when the page supplied it, and editable only when it did not.** What
LinkedIn calls someone is the record; retyping it by hand is how one executive lands in two mandates
under two spellings. `readOnly`, never `disabled` — the value stays focusable and copyable and the
label still names it. The empty fallback is not optional: `canSave` gates on the name, so a read that
came back blank (an extractor miss, or the settle deadline giving up) would otherwise be a row nobody
could file. An edit is never overwritten by a later read; a blank always is. A name locked in wrong is still editable
in the web app's `CandidateDrawer`.

Each extractor is a **pure function over a `Document`**:

```ts
(document: Document) => Partial<ExtractedCompany>   // or Partial<ExtractedPerson>
```

That signature is the whole testing strategy: an extractor touches no `chrome.*` API and no network, so
it runs against a saved HTML fixture under jsdom with no browser at all. An extractor that reaches for
`chrome.tabs` cannot be tested and must be refactored.

- `linkedInCompanyExtractor.ts` and `linkedInProfileExtractor.ts` read `linkedin.com/company/*` and
  `/in/*`, keyed on `document.location` and never on `canonical` — a page-supplied URL would let any
  site declare itself a LinkedIn page. Each reads the name only: an `h1` chain ending at the tab
  title, with a fixture per live layout (the hashed-layout fixture pins the title-tag fallback).
  When it breaks, it breaks quietly — an empty, editable name.
- An extractor keeps its own merge written out field by field, so adding a field fails the build
  until it is merged too.
- Extracted text is **data, never markup**. No `innerHTML`, no `eval`, no injecting page-supplied strings
  into the popup as HTML.

## Conventions

React inside the popup follows the **`react` skill** unchanged — `function` components, `handle*`
handlers, `on*` props, `is`/`has` booleans, PascalCase component files, lowercase directories, named
exports for sub-components, `cn()` for conditional classes, union literals rather than `enum`, and
switching on an RFC 9457 `code` rather than `detail`. Server reads go through TanStack React Query, the
same idiom as `apps/web`, seeded from `chrome.storage.local` so the project dropdown does not spin on
every popup open.

Names carry intent, the same rule the backend follows: `readPageSubject`, not `scrape`;
`extensionSessionStore`, not `store`; `DetectedFieldInput`, not `Field`. Every type name reads standalone.

`apps/extension` imports nothing from `apps/web` and vice versa — two apps, two runtimes, no shared
build. The design tokens in `styles/theme.css` and the `ApiError` shape are the only text that exists in
both; that is deliberate, and a shared package for a few dozen lines would couple the two for less than
it costs.

**The API refuses a request field its DTO does not declare** (`lightmove.web.refuse-unknown-request-fields`). Installed
copies of the extension lag the store by weeks, so a field it sends — `CaptureCompanyRequest`'s and
`SaveCandidateRequest`'s, and `refreshToken` on the refresh — is never removed or renamed on the server; retire one
only once no supported release sends it. Adding a field to the extension's payload needs the API to take it first.

The manifest is generated from `manifest.config.ts` so its paths and the bundle cannot drift. Never
hand-edit a built `manifest.json`.

## Commands

```bash
cd apps/extension && npm run dev        # watch build against localhost:5173 — the one to use locally
cd apps/extension && npm run build      # production build; needs LM_WORKSPACE_ORIGIN to be useful
cd apps/extension && npm run build:release  # the zip to upload; refuses to run without an origin
cd apps/extension && npx vitest         # extractors against saved fixtures
cd apps/extension && npx tsc --noEmit   # typecheck
```

To try it end to end: `npm run dev` at the repo root, `npm run dev:db:apollo` once so the company
universe exists, `npm run dev` in `apps/extension`, load `apps/extension/dist` unpacked at
`chrome://extensions`, then visit `/extension/connect` to pair.

## The origin and the id are configuration, not literals

**The workspace origin is fixed at build time** by `LM_WORKSPACE_ORIGIN`, because the manifest asks
Chrome for permission on that exact host and a permission cannot be computed at runtime.
`vite.config.ts` resolves it once and writes the same value into both the manifest and the bundle — do
not add a second place that decides it. A production build with no origin falls back to a deliberately
fake placeholder and warns; `build:release` refuses outright.

**The extension id differs between development and the store.** The pinned manifest key fixes it for
unpacked loading only; the Web Store assigns its own when the item is created. Two places take it as
configuration from **one** variable, `EXTENSION_ID` (`dev` names the development id; unset fails the deploy): the deploy
puts it in the API's CORS allow-list and passes it as a `--build-arg` that `apps/web/vite.config.ts`
freezes into the bundle for the pairing page. Get it wrong after publishing and the extension is
refused with nothing useful in the response. Never re-hardcode it.

**The allow-listed origin is a browser convenience, not a gate.** The development key is committed, so
anyone can build an extension carrying it and speak from that origin — and the entry applies to the
whole `/api/v1` surface, not just the extension's own routes, because CORS is configured once for the
API. Nothing may be authorised by the caller having reached us: every route still demands the bearer
token and re-reads the roles. Never move a decision onto the origin.
