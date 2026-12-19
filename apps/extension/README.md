# UNCAVA Capture

A Chrome extension that reads whatever the page you are looking at is about — a company or a person —
and writes it into a mandate. A company lands in its universe (shortlisting is decided on the Companies
screen); a person lands in its people, mapped to one of its triaged companies where the mandate already holds
their employer under that name.

Its own workspace: it imports nothing from `apps/web` and shares no build with it. What it does share
is the API, and **everything it writes with already existed there**, behind the same `WORK_EXECUTE`
gate the mandate's own screens go through:

| What | Endpoint | The manual surface it mirrors |
|---|---|---|
| The dropdown | `GET /projects` | — |
| A company | `POST /projects/{id}/triage/capture` | the Companies screen's Add-company panel |
| A person | `POST /projects/{id}/candidates` | the Add-executive drawer |
| Undo | `DELETE` on either row | the Companies grid's own remove |

A capture is just `source: "extension"` on paths that also take a row typed in by hand, and the popup
sends a strict *subset* of the fields those forms send. **A field it captures must already be a field
the manual form captures** — adding one is a change to both, and a story of its own.

This extension adds **no triage code and no candidate code**. The only thing it needed that did not
exist is a session of its own, which is the pairing flow below.

Design source of truth: `uncava-design/Extension.dc.html` and `Extension.handoff.md`.
Coding standard: `.claude/skills/chrome-extension/SKILL.md` — read it before changing anything here.

## Running it

```bash
npm run dev                              # at the repo root: database, API and the web app
cd apps/extension && npm run dev         # watch build against http://localhost:5173
```

Then load it: `chrome://extensions` → Developer mode on → **Load unpacked** → pick
`apps/extension/dist`. Open it with the toolbar icon or `⌥⇧L`.

**`npm run dev` is the one to use locally.** It targets the Vite dev server, which proxies `/api` to
the API exactly as the web app does. `npm run build` is a production build and targets whatever
`LM_WORKSPACE_ORIGIN` names — nothing, by default, so it falls back to a placeholder host and says so
loudly. That build typechecks and bundles (which is all CI wants of it) but cannot talk to anything.

Both build **every** part — popup, service worker, and the separately-bundled page reader. Running
`vite build` by hand does not, and leaves a manifest pointing at a file that is not there.

### Where a build points

The workspace origin is fixed at **build time** and cannot be changed afterwards: the manifest asks
Chrome for permission on that exact host, and a permission cannot be computed from something a user
types later. One environment variable decides it, and `vite.config.ts` writes the same value into both
the manifest and the bundle so they cannot disagree.

| `LM_WORKSPACE_ORIGIN` | Mode | Result |
|---|---|---|
| unset | `dev` | `http://localhost:5173` |
| unset | production | a placeholder, with a warning — **not shippable** |
| set | either | exactly what you set |

The deployed workspace is `https://beta.uncava.com`, and the placeholder is deliberately not it — a
production build has to say where it points:

```bash
LM_WORKSPACE_ORIGIN=https://beta.uncava.com npm run build
```

`uncava-capture-beta.zip` is that build, zipped without its source maps, for loading unpacked. It keeps
`key` on purpose — deploys run with `EXTENSION_ID=dev`, so beta's CORS and pairing page accept only the
pinned id, and `build:release` (which strips `key`) would produce an extension beta refuses. Rebuild it
after the build above with `cd dist && zip -qr ../uncava-capture-beta.zip . -x '.*' '*.map'`.

To capture a company that resolves against the Apollo universe you need the universe locally:
`npm run dev:db:apollo` once, from the repo root.

## Pairing

The extension does not use the web app's session cookie, and deliberately: that cookie is
`SameSite=Strict`, host-only and scoped to `/api/v1/auth`, and letting another origin present it would
mean removing every attribute that protects it. Instead:

1. The popup's **Open Uncava** button opens `<workspace>/extension/connect`.
2. That page — where you are already signed in — asks the API for a refresh token of its own.
3. It hands the token to this extension with `chrome.runtime.sendMessage(EXTENSION_ID, …)`, which the
   manifest permits through `externally_connectable` and the service worker accepts only from the
   workspace origin.

Step 3 is addressed, not broadcast, and that matters: `window.postMessage` would deliver the token to
*every* listener in the frame — including content scripts belonging to any other extension the
consultant has installed.

The result is an ordinary refresh-token family with a shorter TTL, listed in **Settings → Active
sessions** as *Uncava Capture* and revocable from there. Signing out of the extension leaves the
browser session alone, and vice versa.

Pairing is a **one-time click, never a login**: on `/extension/connect` you are already signed into the
web app, so nothing asks for a password — one button mints the token. After it lands the connect tab
closes itself and the panel, which watches `chrome.storage` for the session, flips straight to the
capture form. From then on the panel opens already-signed-in without any step (the stored profile is
read with no network call), until the token is actually revoked or expires. Being asked to connect
*repeatedly* is not the flow — it means the paired token was invalidated, most often by a local database
reset dropping `app_lm_refresh_token`; re-pair once and it sticks.

## Publishing to the Chrome Web Store

```bash
LM_WORKSPACE_ORIGIN=https://beta.uncava.com npm run build:release
```

That produces `release/uncava-capture-<version>.zip`, ready to upload. It refuses to run without a
deployed https origin, strips `key` from the packaged manifest, drops the source maps, refuses a
manifest whose permissions differ from the ones the store justifications cover, and zips the *contents*
of `dist/` rather than the folder — things that are easy to get wrong by hand and each of which fails
quietly.

**The published extension has a different id from the one you develop with.** The pinned key in
`manifest.config.ts` fixes the id for unpacked loading; the Web Store assigns its own when the item is
first created, and you cannot choose it. So the id is configuration, and it is wrong until you have
published once.

**One variable, `EXTENSION_ID`** — the `EXTENSION_ID` repository variable for the deploy workflow, or
an env var for `ops/gcp/deploy.sh`. It reaches two places from there, and the deploy passes it to both:

| Where | How it arrives | What breaks if it is wrong |
|---|---|---|
| API CORS allow-list | `WEB_CORS_ORIGINS` on the Cloud Run service | Every request from the extension is refused, with nothing in the response saying why |
| The pairing page | `--build-arg EXTENSION_ID`, frozen into the bundle by `apps/web/vite.config.ts` | Pairing reports "extension not detected" forever |

So the order is: upload once → note the assigned id → set it → redeploy once the review approves, then
publish (`web-store.md` §8). The deploy workflow refuses an empty `EXTENSION_ID`; `dev` names the
development id, which is right for a locally-loaded extension and right for nothing else.

### How the web app offers it

`apps/web/src/features/extension/` offers the store listing (`CAPTURE_STORE_URL`) to staff on desktop Chromium only,
and only while the extension does not answer the connect page's ping or the account holds no `EXTENSION` session:
a Home card (Not now snoozes it 30 days per person, in `localStorage`), the account menu's Get / Connect Chrome
extension, and a line under an empty Pipeline. The ping is asked again on returning to the tab, so the card turns into
Connect after the store tab installs it. Design: `../uncava-design/ExtensionInstall.dc.html`.

### The listing

**[`web-store.md`](web-store.md)** is the submission runbook: account setup, the listing copy, the
permission justifications and data-use answers to paste, the reviewer's test account, and the order that
switches the id without cutting off installed copies. Change it with the manifest — a disclosure that
no longer matches the package is a rejection, and `src/manifest.test.ts` pins the permission set it
justifies.

## Layout

Grouped by which of Manifest V3's three execution contexts a file runs in, because that is the first
thing you need to know about any file here.

| Path | Runs as | Holds |
|---|---|---|
| `src/background/` | the service worker | the session, every network call, the message handlers |
| `src/content/` | injected into a page | the page reader — never a credential |
| `src/popup/` | a document destroyed on close | React; asks the worker for everything |
| `src/api/` | (imported by the worker) | the only code that knows the API exists |
| `src/domain/` | anywhere | domain normalisation, the two destinations, the statuses a capture may file |

## What a capture reads, and why so little

**A name and a URL — deliberately nothing more.** The signed-in 2025 LinkedIn layout has no `h1`,
hashes class names per deploy, serves no JSON-LD, and lazy-mounts everything else — every attempt to
read richer fields off it (career, title, employer, Voyager JSON) proved flaky and was removed. This
is also how the mature tools work: the extension captures who/where, and enrichment happens
server-side later.

On `linkedin.com/in/<slug>` and `/company/<slug>` the captured URL is **built from the address bar's
slug** — never read off the page — so it is present even when the page yields nothing. The name comes
from an injection of the page reader: the `h1` chain where a layout still has one, falling back to
the tab title (`"(3) Name - Headline - Employer | LinkedIn"`), which every layout carries. No
scrolling, and no requests of our own against LinkedIn, ever.

**The read waits for the page to catch up with its address, and that is the whole staleness story.**
LinkedIn navigates with `pushState`, so `tab.url` and `document.location` flip to the new profile at
the same instant while the DOM and the tab title still describe the previous one — which is why
comparing one address to another can never catch it, and why the panel used to offer the person the
consultant had just left. `pageSettleEvidence.ts` asks the other question instead: does anything about
the *content* say it belongs elsewhere — a `canonical` naming another slug, or the same name that was
read at a different page. While it does, `activePage.ts` re-injects on a 150ms grid for up to ~3s.
Past that the name comes back empty rather than wrong, and the re-read that follows LinkedIn's title
change fills it in.

The last confident read is kept per tab in `chrome.storage.session`, because that is what makes "the
same name at a different page" recognisable at all — the signed-in layout declares no `canonical`, so
on the layout consultants actually use it is the only evidence there is.

**The plugin reads LinkedIn only.** On any other site the panel says so and offers an
"Open Uncava" button to the selected mandate's Companies page (the projects list when none is
selected) — manual adds live in the app. A LinkedIn page that names nobody (the feed, search, jobs)
asks for a profile or company page instead.

## Adding a page extractor

Extractors live in `src/content/pageReader/extractors/` and are pure functions:

```ts
(document: Document) => Partial<ExtractedCompany>   // or Partial<ExtractedPerson>
```

No `chrome.*`, no network — which is what makes them testable against a saved HTML fixture with no
browser. Write the extractor, save a fixture beside it in `__fixtures__/`, add it to the merge in
`readPageSubject.ts` **at the end** (the merge takes the first non-empty value per field, so
appending can only fill gaps and never break a page that already worked), and test it:

```bash
npx vitest
```

An extractor that stops matching should return nothing rather than throw — a field it had nothing to
say about comes back empty, and **an empty field is the one the consultant can type in**.

## What is typed, and what is only shown

The detected name is **locked** whenever the page supplied it: what LinkedIn calls a person or a
company is the record, and retyping it by hand is how one executive ends up in two mandates under two
spellings. It renders as `readOnly` rather than `disabled`, so the value stays focusable and copyable
and the label still names it for a screen reader.

It falls back to a real editable input when the read came back **empty**, and that is load-bearing
rather than a nicety: `canSave` gates on the name, so a page the extractor missed — or a read the
panel gave up on past its settle deadline — would otherwise be a row nobody could file. A name typed
into a blank field stays the consultant's: a read landing late fills a blank, never an edit.

The note and the status are the two fields that are always written rather than read. The status is a
choice — four of the drawer's seven, defaulting to identified and returning to it on every new profile,
because a judgement about one person must not carry across to the next. And a name locked in wrong (the title parser splits
on dashes, so "Amira Haddad - MBA" can lose its suffix) is still editable afterwards in the web app's
`CandidateDrawer` — the panel is not a one-way door.

## Permissions, and why each one is here

`storage` — the paired session and the last-used mandate. Nothing else is stored.
`scripting` — injects the page reader into the LinkedIn tab the panel is looking at.
`sidePanel` — the capture surface. `offscreen` — a hidden page that reads the browser's light/dark
setting so the toolbar icon stays visible.
No `tabs`: the panel needs to know *which* page a tab is on, and Chrome hands the worker a tab's URL for
any host the manifest already holds — LinkedIn and the workspace. Every other tab's URL reads as
undefined, which is exactly "not LinkedIn" for `panelAvailability.ts`, without the install-time
"read your browsing history" warning `tabs` carries.

**The panel is hidden and the toolbar icon greyed on every tab that is not LinkedIn** — Chrome's own
documented recipe for a site-specific panel, per-tab `sidePanel.setOptions({ tabId, enabled })` driven
from `tabs.onUpdated`. Chrome *hides* rather than closes, and brings the panel back by itself on
returning to a tab where it was open, so the panel still follows the consultant profile to profile.
**The manifest deliberately has no `side_panel` key**, and that is the part that actually makes the
scoping work. A `default_path` there creates a *global* panel which shows on every tab and is **not**
overridden by per-tab `setOptions({ tabId, enabled: false })` — the icon greys out and the panel sits
there anyway. So the path is named by the worker on every per-tab enable instead
(`SIDE_PANEL_PATH` in `buildTargets.ts`), and the global default is explicitly turned off at startup.
Leaving the path off an enable is the mirror trap: the tab comes back enabled and pointing at nothing,
so the icon lights up on LinkedIn and clicking it opens no panel. Both of those shipped once.

Three more parts are easy to leave out and all are load-bearing: a **sweep of already-open tabs** at
worker startup and on `onInstalled`, because `onUpdated` only fires on a change; **`tabs.onActivated`**,
because a tab the worker has never judged now has no panel path *and* no global default to fall back
on, so its toolbar click would open nothing; and **`chrome.action.disable(tabId)`**,
because with `openPanelOnActionClick` a disabled panel makes the toolbar click do nothing *silently*,
which reads as a broken extension rather than one that is not for this page. A tab with no URL yet is
unavailable, not skipped. This adds no permission and guards nothing — `host_permissions` already made
every other site unreadable; it is what the toolbar says about that.
`offscreen` — a hidden page that watches Chrome's light/dark setting, which the service worker cannot
read, so the toolbar icon is black on a light toolbar and white on a dark one. It reads no site and
holds nothing.
`sidePanel` — the capture surface is a side panel, not a popup, so it stays open while you read.
`host_permissions` — the workspace origin, plus `*://*.linkedin.com/*`: the one site the plugin
reads, standing so the panel keeps working as you move between profiles without a grant prompt per
tab. Every other site gets the LinkedIn-only message — no `activeTab`, no optional hosts, no
`content_scripts`, and nothing close to an `<all_urls>` licence.

## The pinned key

`manifest.config.ts` pins a public key so the extension's id — and therefore its
`chrome-extension://…` origin — is the same on every build. The API allow-lists that origin for CORS
(`lightmove.web.cors-allowed-origins`), and without the pin Chrome would mint a new id on every
unpacked load and every request would be refused.

The matching **private** key is not in this repo and is not needed: it signs a self-hosted `.crx`, and
neither loading unpacked nor publishing through the Web Store — which does its own signing — requires
it. If self-hosted distribution is ever wanted, a new keypair is generated then and the CORS entry
updated to match.
