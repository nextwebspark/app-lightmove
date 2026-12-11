# GDPR: every screen change so far (epic #917)

What the GDPR work has changed on screen, and how to reach each change. Back-end-only work (log masking, audit ids,
the residency ADR, the accountability documents) is listed at the end only to say it has no screen. State as of
2026-11-30, `main` at #1587 (epic #1467 phase 4); the consent screens follow the 2026-12 simplification (V280).

Each row names the click path from the app's sidebar, who sees it, whether `DATA_PROTECTION_ENABLED` gates it, and
the PR that shipped it. The feature docs beside this file hold the rules behind each screen.

## Is it on?

| Gate | Effect on screen |
|---|---|
| `DATA_PROTECTION_ENABLED` (#1260) **on in production**, with `SUPPRESSION_LIST_ENABLED` (confirmed 2026-12-11) | Off, the Candidates drawer has no ⋯ menu, Data & retention shows only *AI on people*, the privacy Show choices are hidden, the outreach footer is not added and the `/privacy/:token` and `/privacy-notice/:key` pages have nothing to open. |
| `PRIVACY_STANDARD_NOTICE_ENABLED` (V285) **off until counsel signs off the text** | On, Candidate privacy's **Privacy notice** choice and the `/privacy-notice/:key` page, and a firm with no link of its own sends notices under Uncava's standard one. Off, the card asks for the firm's own *Privacy notice link* as before and the page opens nothing. |
| Candidate privacy → **Track consent** on | Adds every consent control: the drawer's consent chip, the Pipeline marks, the consent popup, the Consent column and filter (#1267 phases 2–4, 2026-12 simplification). Can only be turned on once the firm's name and privacy contact are saved (a new workspace starts with both, and with Uncava's standard notice as its notice link). A jurisdiction the deployment lists in `consent-mode-jurisdictions` (the UAE's three by default) holds it on and locked (#1479). |
| `LEGAL_DPA_VERSION` + `LEGAL_DPA_URL` | Adds the DPA tick when founding a workspace. Blank, no tick. |
| Not gated, **live** | AI on people (#1300, in `v0.36.0`), the terms ticks (#928), account deletion and Download my data (#926), workspace deletion (#926), the booking page and extension privacy notes (#929). |

`npm run dev` starts with the flag off, unlike production. To see the gated screens locally, start it with
`DATA_PROTECTION_ENABLED=true SUPPRESSION_LIST_ENABLED=true npm run dev` (see [use-cases.md](use-cases.md) §7), sign
in as an admin and fill in Settings → Data & retention → Candidate privacy.

## Navigation map

```
Sign-up and sign-in (no session)
├── /signup ........................... terms tick                                   #928
├── /auth/accept-invite ............... terms tick                                   #928
├── /signup/terms ..................... "One more step" after a first Google/LinkedIn sign-in   #928
├── /signup/workspace ................. DPA tick                                     #928
└── /login ............................ "Your account was deleted." notice           #926

Every signed-in screen
└── "We've updated our terms" sheet, when the terms version changes                  #928

Sidebar → Candidates (/candidates)
├── Filter → Show: Not notified                                                     #923
├── Filter → Consent · Consent column (Track consent)                              #1478 #1586 (2026-12 simplification)
├── Add to position: "no consent" warning, record their answer or ask by email     #1476 #1586
├── Selection bar: Privacy notice · Ask for consent                                  #923 #1267
└── Click a person → drawer
    ├── ⋯ More: Send privacy notice… · Mark as notified…
    │           Restrict processing… / Lift restriction · Export personal data… · Delete person permanently…
    ├── Header: consent chip → consent popup · Processing restricted pill and note · Opted out by email / Do not contact   #920 #924 (2026-12 simplification)
    ├── Notes tab: the proof notes, tagged Consent, locked while the answer stands   (2026-12 simplification)
    ├── Positions tab: a consent chip per position                                  (2026-12 simplification)
    └── Documents tab → upload tray: "no consent" warning on a CV                   #1476 #1586

Sidebar → a position (/projects/:projectId)
├── Companies → any stage → Pipeline view → card: consent mark · ⋯ Consent… · UAE visibility prompt   #1267 (2026-12 simplification)
├── Companies → any stage → Table / Map → Advanced ▾ → Consent register              #1267
├── Companies → executive drawer: restricted strip · AI buttons follow the AI switches   #920 #922
│   └── consent button beside the stage · full page: Details rail → Consent row       (2026-12 simplification)
└── Outreach (/projects/:projectId/outreach)
    ├── Candidate pane: consent chip · Client visible switch → UAE visibility prompt   #1267 (2026-12 simplification)
    ├── Add to sequence: privacy footer preview                                      #924
    └── Reply composer: privacy footer preview                                       #924

Settings (avatar menu → Settings)
├── Your account → Profile ............ Download my data · Delete my account         #926
├── Your account → Notifications ...... "A candidate objects or asks for their data" (admins) · stop-email wording   #923 #924
├── Your account → API keys ........... candidates.demographics:read scope           #922
├── Your account → Workspaces → New ... DPA tick                                     #928
├── Workspace → General ............... Delete workspace (grace period, certificate) #926
└── Workspace → Data & retention (/settings/data)
    ├── AI on people                                                                 #922
    ├── Candidate privacy: jurisdiction · Track consent · consent for all roles lasts · notice versions · reminder email (+ consent register download)   #923 #1267 #1479 #1474 #1477 #1583 #1584 #1587 (2026-12 simplification)
    ├── Candidate retention, with a row each opening a drawer:                       #921 #1475 #1585
    │   ├── Due for deletion (?list=due)                                             #921
    │   └── Suppression list (?list=suppression)                                     #920
    ├── Sub-processor changes (Object…, also opened by the notice email's link)      #1491
    └── Export workspace data                                                        #926

Notification bell .................... privacy requests, opt-outs, consent answers   #923 #924 #1267

Public pages (no session)
├── /privacy/:token ................... the candidate's privacy page and consent answers   #923 #924 #1267
├── /privacy-notice/:key .............. Uncava's standard privacy notice in the firm's name   V285
├── /oauth/consent .................... demographics scope listed for AI apps       #922
└── /book/:slug ....................... scheduling-provider privacy line            #929

Chrome extension (LightMove Capture)
├── Capture refusal: suppressed / processing restricted                              #920
└── Settings screen → Privacy                                                        #929
```

## 1. Settings → Data & retention

Route `/settings/data`. Sidebar: Settings → **Workspace** group → **Data & retention**. Admins only (the Workspace
group is hidden from members and clients). With the flag off the page shows only the first card and Sub-processor
changes.

Every card is a title, one line, its controls, and a footer with **Learn more** (its section of
`uncava.com/docs/privacy/data-and-retention-settings`, AI on people's of `uncava.com/docs/ai/how-uncava-uses-ai`) and,
for a form, **Save changes**. The explanation of each setting lives on that public page, not on the card.

| Card | What it does | Flag | PR |
|---|---|---|---|
| **AI on people** | Two switches: Draft assessments with AI, AI-enrich on capture. Infer gender and Infer nationality, and the confirmation that cleared them, were removed in #1468. New workspaces start with both on (V279). | No | #1300, #1468 |
| **Contact lookup** | One switch, *Find email and phone*, shown where the deployment offers lookup. Off: the drawer keeps Find email and Find phone, disabled with the reason; contacts already found stay. A UAE workspace reads it off, cannot turn it on, and is told why (until the provider's written approval). | No | #1480 |
| **Candidate privacy** | Firm's legal name, privacy contact email, default lawful basis. **Privacy notice**: *Uncava's standard notice* (with Preview, the default) or *Your own notice* and its link; locked once a version of the firm's own is published (V285). With the standard notice switched off, a *Privacy notice link* field alone. **Track consent**, one switch, locked off until the firm's details are saved ("Save your firm's details first."); with it on, *Consent for all roles lasts* 12, 24 or 36 months (24 by default) and one line on how long each answer lasts. The Mode, the three purposes, *Valid for* and *Ask again N days before consent ends* are gone (2026-12 simplification). A download of the **consent register** CSV for the whole workspace, audited. **Jurisdiction** select: a UAE jurisdiction holds Track consent on and locked, "Required in the UAE, so it stays on." (#1479). **Privacy notice versions**: the version in force, the rest behind History, how many people were last told under an older one, Publish a new version (#1474). **Reminder email**: "Sent once, 30 days before all-roles consent ends", Edit reminder email opens a dialog with the subject and message with the offered variables, a live preview inside Uncava's fixed frame (Yes, keep me · Let it end), Reset to Uncava's wording (#1477). | Yes | #1328, #1341, #1343, #1583, #1584, #1587, 2026-12 simplification |
| **Privacy requests** | Open requests: how many and when the next is due, a flag for the overdue or those due this week, **Review** opens the drawer (`?list=requests`). **Log a request** (footer) opens a dialog: Person (search candidates), They asked for (A copy of their data · Delete their data · Correct their details · Something else), Received on (not after today), Your reference (optional, "Use your own code, never their name"). | Yes | Phase 5 |
| **Privacy requests** (drawer) | Open requests, soonest due first: name, due pill (red once overdue, amber from 7 days out through the due day), what they asked, where it came from and when, the reference; **Open** (the person) and **Mark answered**. Exporting answers a copy, deleting answers all of theirs. Empty state "No open requests". | Yes | Phase 5 |
| **Candidate retention** | "Keep candidates untouched for" N months. The never-contacted rule (#1490) has a card of its own below it, **Never-contacted candidates**, only while that rule runs: how many match today (added over N months ago, 6 by default, never contacted, no consent, on no live position, never kept), **Delete…** behind a warning that asks the number typed back, and **Delete automatically every day**, off by default, which asks before it turns on. With Track consent on, one line says a yes in force keeps a person past this period: all roles for the firm's months from their last yes, one role while it is open and 12 months after; the clocks themselves are on the docs page (#1475). Two rows end the card: Due for deletion (its count, **Review**) and Suppression list (its count, **Manage**), each opening a drawer. | Yes | #1186, #1490, #1585, 2026-12 simplification |
| **Due for deletion** (drawer) | Candidates past the period, one compact row each (name, title · employer, last activity · positions · owner), select some or all, **Keep** (another period from today) or **Delete selected**. Empty state "Nobody is due for deletion". Nothing is deleted on its own. | Yes | #1186 |
| **Suppression list** (drawer) | Who may never be added again. Add by LinkedIn profile and/or email (hashed on save) with a reason (*Added by an admin* or *Objected*); remove with a confirmation. | Yes | #1186 (list itself #1178) |
| **Sub-processor changes** | Each new sub-processor Uncava announced (provider, what it receives, Takes effect / In effect since). **Object…** until it takes effect opens *Object to {provider}*: "Why do you object?" (required, 2,000 characters, counted), **Send objection**; once sent the row reads "You objected on {day} · Change". A change already in effect says it can no longer be objected to. The notice email's Object link opens `/settings/data?object={id}`. | No | #1491 |
| **Export workspace data** | Start export → "Building your export…" → emailed when ready. | Yes | #1188 |

Copy: the page subtitle switches between "What the AI may do with the people you hold." (flag off) and "Privacy,
retention and what the AI may do with the people you hold." (flag on).

## 2. Candidates page and the person drawer

Route `/candidates`. Sidebar: **Candidates** (mobile: the Candidates tab). Staff only.

### 2.1 Views (toolbar Filter → Show, one at a time)

| View | Shows | Shown when | PR |
|---|---|---|---|
| Not notified | Held more than 30 days and never told | Flag on | #1328 |

The three consent views (Asked, no answer · Consent ending in 30 days · Declined or withdrawn, #1341) are gone from
Show (2026-12 simplification): Filter → **Consent** (Track consent on) offers All roles · Named roles only · No consent
yet · Asked, waiting · Declined, replacing **Valid consent** (#1478), and the **Consent** column draws each row's chip.
#1586, 2026-12 simplification

### 2.2 Selection bar (tick one or more people)

| Action | Opens | Shown when | PR |
|---|---|---|---|
| Privacy notice | `SendPrivacyNoticeDialog` for the selection | Flag on | #1328 |
| Ask for consent | The Ask by email dialog for the selection: one email about future roles (Yes – keep me for future roles · No – please don't contact me), how many will be asked and who is skipped, and why | Track consent | #1341, 2026-12 simplification |
| Add to position | Now refuses suppressed and restricted people with a toast naming why. With Track consent on it warns, without blocking, how many haven't agreed to be considered for this role or for all roles: record their answer, or ask them by email once they're on it (#1476) | Always | #1178, #1180, #1586 |

### 2.3 The drawer's ⋯ menu

Open a person (click their row) → **⋯** at the top right of the drawer ("More for {name}"). The menu exists only with
the flag on.
Ask for consent… and Record an answer… left it in the 2026-12 simplification: the header's consent chip opens the
consent popup, which asks by email too.

| Item | Who | Opens | PR |
|---|---|---|---|
| Send privacy notice… | Staff | `SendPrivacyNoticeDialog` (email preview) | #1328 |
| Mark as notified… | Staff | `MarkNotifiedDialog` (the day they were told another way) | #1328 |
| Restrict processing… | Anyone on the team | `RestrictProcessingDialog`: reason, optional "also add to the suppression list" | #1180 |
| Lift restriction | Whoever set it, or an admin | Lifts at once, toast "Restriction lifted" | #1180 |
| Export personal data… | Admin | `SubjectAccessExportDialog` → Download (one zip) | #1288 |
| Delete person permanently… | Admin | `ErasePersonDialog`: preview counts, type the name back, optional suppression | #1179 |

### 2.4 The drawer's own content

| Where | What | PR |
|---|---|---|
| Header | **Processing restricted** pill; a note with reason, who, when, and Lift (or "Only {name} or an admin can lift it.") | #1180 |
| Header | **Opted out by email.** banner while do not contact stands after an email opt-out; **Do not contact** banner otherwise | #1330 |
| Header | **Do not contact** pill: with data protection on, a confirm dialog ("Mark {name} do not contact?") records their objection; clearing it while they are suppressed answers "They objected to being contacted. An admin can lift that from the suppression list in Settings." | #1489 |
| Profile tab → **Privacy** block | Removed (2026-12 simplification): the lawful basis is the firm's default, and Send privacy notice / Mark as notified stay in the ⋯. It held the lawful basis select, Notified / Not notified, the consent and share rows and the standing line | #1328, #1341, #1343, #1585 |
| Header → **consent chip** (Track consent on) | Before Do not contact, on one line with it: Consent · all roles · Consent · 1 role · Consent · {n} roles · No consent · No consent · asked {date} · Ended {date} · Declined; the tooltip names the roles, says how long it lasts and what the proof holds. Opens the consent popup (`ConsentPopup`): the answer now, See proof, Renew; Their answer (Yes · all roles · Yes · only some roles, ticking positions: their positions you work on, open first and Closed below, {n} of {m} ticked, Select all, a search past 8, roles already a yes locked, and how many of their positions aren't yours to record for; off when you work on none · No consent yet · Declined), none pre-selected; the proof in the note composer (Note · Call · Meeting · Email · LinkedIn · WhatsApp, When it happened, Insert picture, Attach file, an email reply's Quote it); Email {name} a copy (never for Declined); Save off until the note holds something; History; Ask by email instead | 2026-12 simplification |
| Positions tab | A consent chip on each position's card, opening the popup on that role | 2026-12 simplification |
| Notes tab | The proof: a note tagged Consent · all roles / this role only / declined, locked while the answer stands ("Proof of consent, kept while the answer stands"); its pictures and files also under Documents as Consent evidence | 2026-12 simplification |
| Documents tab → upload tray | A CV for someone with no consent in force warns, with Record their answer (#1476) | #1586 |
| Activity timeline | New lines: privacy notice sent / marked, restriction set / lifted, opted out, recorded consent (with See proof), asked for consent by email, an answer cleared as recorded by mistake, Declined consent: do not contact | #1180, #1328, #1330, #1341, #1343, 2026-12 simplification |

## 3. A position

### 3.1 Companies → Pipeline view (consent)

Route `/projects/:projectId/companies/:stage`, view switch **Pipeline**. Track consent on. The share badges, Ask to
share with client… and its dialog are gone (2026-12 simplification): a yes for this role covers showing them to its
client.

| Change | PR |
|---|---|
| Each card carries one **consent mark** beside the client-visible eye (full all roles, half this role, empty ring no consent yet, struck red declined); hover says the answer, how and when; a click, or the card's ⋯ → **Consent…**, opens the consent popup on that role. Read from `GET /projects/{projectId}/consents` | 2026-12 simplification |
| In a UAE jurisdiction only, turning someone with no consent client-visible opens **"No consent from {name} yet"**: Cancel · Show anyway · Record consent (warn, never block; Show anyway is noted in the audit log). Elsewhere nothing asks; hiding never asks | #1343, 2026-12 simplification |
| Someone who declined (or withdrew), or whose processing is restricted: the switch is locked off with a red **Hidden from {client}** chip and a tooltip saying why; a Declined hides them on every position | #1488, 2026-12 simplification |

### 3.2 Companies → Table / Map → Advanced ▾

**Consent register**: every answer and its proof for that position as a CSV, audited. Track consent on. #1343, 2026-12 simplification

### 3.3 Executive drawer (open a person from a position)

| Change | PR |
|---|---|
| A strip saying processing is restricted; AI, research and outreach actions answer with a toast | #1180 |
| Assessment → **Assess with AI** hidden when *Draft assessments with AI* is off; the automatic background suggestion stops asking for gender or nationality when that switch is off | #1300 |
| Staff only, Track consent on: a consent button beside the stage dropdown (All roles · This role · No consent · Declined) opening the consent popup; on the full page the Details rail's **Consent** row under Client visible, the proof line under it and a mark per Also on position; Notes carries the locked proof note | 2026-12 simplification |

### 3.4 Outreach

Route `/projects/:projectId/outreach`. Staff only.

| Change | PR |
|---|---|
| Candidate pane → a **consent chip** under Client visible (All roles · This role · No consent · Declined), opening the popup on the position; **Client visible** opens the same UAE-only prompt, and is locked off for someone who declined | #1343, 2026-12 simplification |
| **Add to sequence** dialog: the privacy footer drawn read-only under the email ("{firm} holds your professional details, which came from … Our privacy notice · Stop emails from us") | #1330 |
| Reply composer: the same read-only footer preview | #1330 |
| Runs stopped by an opt-out read **Opted out**; restricted people are refused at enrolment | #1180, #1330 |

## 4. Settings, outside Data & retention

| Where | Change | Who | PR |
|---|---|---|---|
| Your account → **Profile** (`/settings/profile`) | **Download my data** card; **Delete my account** card → `DeleteAccountModal` (the only admin of a workspace or only lead of a live position is shown what to hand over first; confirms with password, two-factor code or a fresh provider sign-in) | Everyone | #1190 |
| Workspace → **General** (`/settings/general`) | **Delete workspace** row and modal: Now (members lose access) / {N}d (purged, deletion certificate emailed), an "Export first." link to Data & retention, typed name to confirm | Admin | #1188 |
| Your account → **Notifications** (`/settings/notifications`) | New switch "A candidate objects or asks for their data" (admins only, emailed at once); the bounce switch now reads "An email of mine bounces, or someone stops my emails" | Staff | #1328, #1330 |
| Your account → **API keys** (`/settings/api-keys`) | New scope `candidates.demographics:read` ("Their gender and nationality, where your team recorded them.") | Staff | #1300 |
| Your account → **Workspaces** → New workspace | DPA tick when the deployment names a DPA | Staff | #1331 |

## 5. Sign-up, sign-in and the terms

None of it is behind the flag.

| Route | Change | PR |
|---|---|---|
| `/signup` | An unticked terms box (`LegalConsent`), sent as ticked rather than hard-coded | #1331 |
| `/auth/accept-invite` | The same terms tick for an invitee | #1331 |
| `/signup/terms` | **One more step**: a first Google or LinkedIn sign-in now asks for the tick before the account exists; "This sign-up has expired" after ten minutes | #1331 |
| `/signup/workspace` | DPA tick when founding a workspace (configured deployments only) | #1331 |
| Every signed-in screen | **"We've updated our terms"** sheet when the stored version is outdated, until ticked or signed out (booking and privacy pages excepted). No version bump has shipped yet, so nobody sees it today. | #1331 |
| Every signed-in screen, admins only | **"Accept the Data Processing Agreement"** sheet while the workspace has not accepted the current version (founded before it, or on an older one), until ticked or signed out; after the terms sheet. Members and clients see nothing. Dormant until the DPA is published. **Hidden for now** (not mounted in `main.tsx`) | #1332 |
| `/login` | "Your account was deleted." notice after account deletion | #1190 |

## 6. Public pages (no session)

### 6.1 The candidate's privacy page — `/privacy/:token`

Reached from a privacy notice email, a consent request email, or the outreach footer. Flag on.

| State | What it shows | PR |
|---|---|---|
| Privacy notice | "What we hold about you, and your choices": What we hold, Where it came from, Why we may hold it, Your choices — **Don't contact me again**, **Send me a copy of my data**, **Delete my data** | #1328 |
| `?action=opt-out` | "Stop emails from {firm}?" asked once (a mail scanner's fetch opts nobody out), then See all your choices | #1330 |
| Consent request | Equal answer buttons, none picked unless the email's `?answer=` names one: Yes – this role and future roles · Yes – this role only · No – please don't contact me (about future roles alone: Yes – keep me for future roles · No – please don't contact me; the reminder: Yes, keep me · Let it end). A pick shows "You chose: …", what it means, one **Confirm** and **Change my answer**; only Confirm records. An answered or closed request says what was said | #1341, 2026-12 simplification |
| Your answer (manage link) | The answer in force; **Change your answer** narrows it to this role only (which also ends keeping their details for other roles) or to No (their objection), each asked once more | #1341, 2026-12 simplification |
| Share request | Retired: a yes for this role covers showing them to its client (2026-12 simplification); a link sent before still answers | #1343 |
| Expired / invalid | "This link has expired" · "This link isn't valid" | #1328 |
| Every state | Once Uncava's notice to executives is published: **How Uncava handles your details** after "This page is provided by Uncava"; the same link in every candidate email's footer and in the outreach and email previews | #1490 |

### 6.2 Uncava's standard notice — `/privacy-notice/:key`

The firm's notice link until it links its own: the outreach footer's "Our privacy notice", every privacy email and the
privacy page all point here. Behind `PRIVACY_STANDARD_NOTICE_ENABLED` as well as the data protection flag. The wording is a draft for counsel ([hosted-privacy-notice.md](hosted-privacy-notice.md)).

| State | What it shows | PR |
|---|---|---|
| Notice | "Privacy notice for candidates" in the firm's name: who is responsible, what we hold, where it comes from, why, the legal basis, who sees it, transfers, AI, how long, your rights, changes; "Version uncava-2026-12 · Last updated …"; the foot line naming Uncava as the software, with **How Uncava handles your details** | V285 |
| Moved | The firm has since linked its own notice: "This notice has moved" and **Read {firm}'s privacy notice** | V285 |
| Missing | "This notice isn't available" for a key that names no firm, or a deleted one | V285 |

### 6.3 Other public pages

| Route | Change | PR |
|---|---|---|
| `/oauth/consent` | An AI app asking for `candidates.demographics:read` lists it as personal data | #1300 |
| `/book/:slug` | "Our scheduling provider handles the times shown and the details you enter. Privacy" under the scheduler | #1338 |

## 7. Notification bell

| Line | Sub-line | PR |
|---|---|---|
| {person} asked for a copy of their data | From their privacy page · answer within one month | #1328 |
| {person} asked for their data to be deleted | From their privacy page · answer within one month | #1328 |
| {person} objected to being contacted | From their privacy page · answer within one month | #1328 |
| {person}'s privacy request is due soon | Answer by {date} · Settings → Data & retention (admins; also emailed; never for one already overdue) | Phase 5 |
| {person} opted out of emails | — | #1330 |
| {person} answered your consent request | From their privacy page | #1341 |

## 8. Chrome extension (LightMove Capture)

| Where | Change | PR |
|---|---|---|
| Capture result panel | "This person is on your workspace's suppression list, so they can't be added." | #1178 |
| Capture result panel | "Processing is restricted for this person, so they can't be added to a position until it is lifted in Uncava." | #1180 |
| Settings screen → **Privacy** | What Capture reads and sends, with "How we handle it" | #1338 |

## 9. Emails people receive

Not screens in the app, but what candidates and users see from these features: the privacy notice (#1328), the
outreach footer and one-click unsubscribe on every outreach email (#1330), the consent request (three equal answers,
or two about future roles), the reminder, the confirmation of a yes and the copy sent after the team records one
(#1341, 2026-12 simplification; a No or Let it end sends nothing), the share request (#1343, retired), the workspace export ready email and the deletion certificate (#1188), and, to
each workspace admin, the notice of a new sub-processor at least 30 days ahead with its Object link (#1491). Every
privacy email, the reminder's fixed frame included, says how AI is used (#1481), and so does **How we use AI** on the
privacy page.

## 10. GDPR work with no visible change

| PR | What |
|---|---|
| #1177 | The mockups for erase, restrict, retention, offboarding and account deletion (in `uncava-design`) |
| #1185 | The retention schedule and hourly system sweep |
| #1276 | Audit details hold ids; Recent activity resolves names from live rows (looks the same); scorecard drafts cleared on sign-out |
| #1279, #1280 | Masked logs; backups and security-of-processing doc |
| #1327, #1339 | Accountability documents; residency ADR and sub-processor list |
| #1338 (part) | Self-hosted fonts (same look), a full SPA CSP, Mapbox telemetry and the booking widget's reporter off |

## Not built yet

- The `/privacy/requests` page for people a firm does not hold (website #28, needs an artboard).
- The terms version bump that would show the re-acceptance sheet (ships with the counsel-reviewed terms).
