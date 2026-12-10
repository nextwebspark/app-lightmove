# GDPR: consent requests per purpose (#1267 phases 2 and 3; epic #1467 phase 4)

Part of epic #917, step 7, after [privacy-notices-923.md](privacy-notices-923.md) (phase 1). A firm in consent mode asks a
person, per purpose, whether it may keep their details on file, send them market updates, or (phase 3) share their
profile with a client for one position. The person answers on their privacy page, and can withdraw any time.

Since V280 the screens follow [the 2026-12 simplification](#2026-12-simplification-v280): one Track consent switch,
four answers per person and position, one popup, the proof a locked note.

Everything here sits behind `DATA_PROTECTION_ENABLED` and is staff-only: consents never reach `CandidateResponse`, the
talent map, the report, the public API or MCP.

## Decisions taken without counsel ⚖️

Each is a row of [governance-decisions.md](governance-decisions.md) (B7–B11) for counsel to overturn.

- **Warn, never block.** A person whose basis is consent with no keep-on-file consent in force gets `consentWarning` on
  the drawer. AI, outreach and client visibility carry on.
- **Silence is never consent.** A request nobody answers closes as `EXPIRED` after 30 days and changes nothing else:
  not the basis, not retention, not what a client sees.
- **Proof goes with the person.** Consents and their history are deleted on erasure (cascade); the audit trail keeps
  ids and purposes only.
- **Sent as the firm** through Uncava's sender, its privacy contact as reply-to, like a privacy notice.
- **A share names "a confidential client"** unless staff choose to name it (phase 3).

## The model (V223)

| Piece | What |
|---|---|
| `app_lm_workspace_candidate_privacy` | `privacy_mode` `NOTICES \| CONSENT`; the purposes offered (`consent_keep_on_file`, `consent_share_with_client`, `consent_marketing`); `keep_on_file_months` 12, 24 or 36; `consent_renewal_days` 0–90 (0 never asks again) |
| `app_lm_person_consent` | where each purpose stands: `REQUESTED`, `GIVEN`, `DECLINED`, `WITHDRAWN`, `EXPIRED`. No row is never asked. `request_expires_at` is set while a request is open; on a `GIVEN` row it is a renewal waiting. `wording` and `wording_version` keep the sentence last answered; the open request's own sentence and terms (`request_wording`, `request_wording_version`, `request_client_named`, `request_months`) wait beside them and are copied across only by an answer, so asking again never rewrites the proof of a consent given |
| `app_lm_person_consent_event` | append-only: each `REQUESTED`, `ANSWERED`, `RECORDED` (by hand) and `EXPIRED`, with who acted (`STAFF`, `PAGE`, `BY_HAND`, `SYSTEM`) and the sentence shown |
| `app_lm_person_privacy_link` | gains `CONSENT` (a request's page, 30 days) and `MANAGE` (a confirmation's link to withdraw, as long as the longest consent in force; one with no end date, like market updates, counts as 36 months from the answer) |

## How it works

_Superseded by the 2026-12 simplification for asking, answering and the views; the rows and the daily scan below still hold._

- **Asking** (`PersonConsentService`): one person or a selection of up to 500, for keep on file and marketing (a share
  is asked from its position, phase 3). The firm must be in consent mode with its details set. A person is skipped
  when no privacy email may reach them (no email, do not contact, restricted, suppressed), when everything asked is
  already given beyond the renewal window (`already_given`), or when it was asked, or declined or withdrawn, in the
  last 14 days (`recently_asked`) — whether or not that request is still open. Requests and privacy notices share one daily budget and one lock (`PrivacyEmailBudget`).
  The email carries the notice's facts, so it marks the person told (`PRIVACY_EMAIL`).
  Every consent email (request, share request, renewal, confirmation) leaves from the privacy sending address,
  `EMAIL_PRIVACY_FROM` (#1493): `privacy@uncava.com` in production, on the account address's domain (B15).
- **A refused send** is undone by `ConsentRequestMailer`: a purpose the request created is deleted, any other put back
  as it stood (only while the row is still that request's: an answer recorded by hand or a newer request since stands), the person no longer marked told, `CONSENT_REQUEST_FAILED` on the timeline and a failed audit event.
- **Answering** (`PrivacyPageService.answer`): on a `CONSENT` link, `given` or `declined` while the request is open; on
  a `MANAGE` link, `withdrawn`. Answering twice changes nothing. A keep-on-file consent lasts the months the request
  promised (`request_months`, set when it was sent), never the settings at the time of answering; a yes to a renewal extends it from the day it would have ended, and a no leaves it to run to that day.
  Every answer is confirmed by email, listing what was answered; while anything agreed to is in force the email
  carries a `MANAGE` link. A no to a renewal is confirmed as "Not renewed, ends on …". Whoever asked, else the owner,
  else whoever sent the link — the first still on the staff — gets a `CONSENT_ANSWERED` bell (under the replies
  preference). A reopened request link shows what was answered on it, read from the history.
- **By hand**: a colleague records an answer given another way, with its day (today or earlier, a day's slack for a
  browser ahead of UTC). It clears the request's `requested_at`, so a day before the request still leaves the
  consent due for renewal.
- **The daily scan** (`ConsentExpiryScanner`, `lightmove.data-protection.consent-scan`, 03:20 UTC): requests past their
  date close (`EXPIRED`, or a renewal simply closes on a still-given consent); consents past `valid_until` become
  `EXPIRED` (in batches of 500, up to 10,000 a run); keep-on-file consents ending within `consent_renewal_days` are
  asked once more, within the day's budget, paging past the people no email may reach so they never hold back the
  rest.
- **Retention**: a keep-on-file consent in force holds the person out of the review list, and consent lines on the
  timeline never reset its clock, so asking someone does not keep them.
- **Views** (Filter → Show): `consent_asked` (an open request), `consent_ending` (ends within 30 days), `consent_refused`
  (declined or withdrawn).
- **Subject access**: `consents` and `consentHistory` sections.

## Endpoints

_Superseded by the 2026-12 simplification for the doors screens use (`PUT …/consent`, `GET /projects/{projectId}/consents`); the rest still answer for one release._

| Route | Gate | Body → answer |
|---|---|---|
| `POST /api/v1/candidates/{personId}/consent-requests` | `CANDIDATE_POOL_MANAGE` | `{purposes: [keep_on_file \| marketing \| share_with_client], projectId?, nameClient?}` → the person record; a share needs `projectId`, a position they are on and the caller holds `WORK_EXECUTE` on |
| `POST /api/v1/candidates/bulk/consent-requests` | `CANDIDATE_POOL_MANAGE` | `{personIds, purposes}` → `{sent, skipped: [{personId, reason}]}` |
| `POST /api/v1/candidates/{personId}/consents/recorded` | `CANDIDATE_POOL_MANAGE` | `{purpose, projectId?, answer: given \| declined \| withdrawn, answeredOn}` → the person record; a share also needs `WORK_EXECUTE` on `projectId` |
| `POST /api/v1/privacy/links/{token}/consents` | the link | `{answers: [{consentId, answer}]}` → 204 |
| `GET /api/v1/privacy/links/{token}` | the link | gains `purpose` and `consents` |
| `GET /api/v1/projects/{projectId}/share-consents` | `WORK_EXECUTE` | → `{asksToShare, clientNamable, clientName, rows: [{candidateId, status, requestedAt, requestOpenUntil, answeredAt, clientNamed}]}` |
| `POST /api/v1/projects/{projectId}/candidates/{candidateId}/share-consent-request` | `WORK_EXECUTE` | `{nameClient?}` → the row; naming the client of a confidential position `SHARE_CLIENT_CONFIDENTIAL` |
| `GET /api/v1/candidates/export/consent-register` | `CANDIDATE_POOL_MANAGE` | `?position=` narrows to that position's shares → CSV, audited `CONSENT_REGISTER_EXPORTED` |
| `GET /api/v1/projects/{projectId}/export/consent-register` | `WORK_EXECUTE` | → the position's shares as CSV, audited |
| `PUT /api/v1/workspace/candidate-privacy` | `WORKSPACE_MANAGE` | gains `privacyMode`, `keepOnFile`, `keepOnFileMonths`, `shareWithClient`, `marketing`, `renewalDaysBefore` (each optional; left out keeps what is held) |

## Words

_Superseded by the 2026-12 simplification: `ConsentWording` is at `2026-12-06`; the per-purpose words stay for links asked in them._

`ConsentWording` (version `2026-11-16`) and `EmailTemplates` hold the copy `Privacy.dc.html` draws (uncava-design#4),
word for word: the page's sentence per purpose (the one an answer keeps), a renewal's sentence with its dates, each
email bullet, and the confirmation's label per purpose. The SPA's `consentPreview.ts` and `consentPageCopy.ts` mirror
them; a change is made in both.

## Screens

_Superseded by the 2026-12 simplification for screens; the model below still holds for stored rows._

- **Settings → Data & retention → Candidate privacy** (`CandidatePrivacyCard`): Mode (Notices · Notices and consent
  requests), locked until the firm's details are saved; in consent mode the three purposes, "Valid for" and "Ask
  again N days before consent ends".
- **Candidates drawer** (`PersonPrivacySection`, consent mode only): a row per purpose offered or ever asked, its pill
  (Not asked, Asked, Given, Renewal asked, Declined, Withdrawn, Expired) and line; the No consent recorded warning;
  Ask for consent and Record an answer, also in the ⋯ menu. The selection bar's Ask for consent; the Show views
  Asked, no answer · Consent ending in 30 days · Declined or withdrawn.
- **Dialogs** (`features/candidates/components/consent/`): `RequestConsentDialog` (one person, purposes already given
  or asked, declined or withdrawn in the last 14 days locked; a selection answers who it skipped and why after it sends) with the email
  previewed word for word; `RecordConsentDialog`.
- **The public page** (`PrivacyLinkPage` → `ConsentAnswers`): a request asks Yes or No per purpose with nothing
  selected; a renewal asks once; answered lists what was said, on a reopened link too; a closed request says that
  anything unanswered changed nothing. A manage link
  lists what is in force, each withdrawn after one confirmation.
- The bell names `consent_answered` as "answered your consent request".

## Phase 3: share with client

_Superseded by the 2026-12 simplification: a yes for this role covers its client; old share rows still decide as below._

- **What is asked.** Whether the firm may share the person's profile with the position's client, for that one
  position (`SHARE_WITH_CLIENT`, a row per person and position). From the Pipeline card's ⋯ (Ask to share with
  client…), from the client-visibility prompt's Ask first, or ticked beside the other purposes in the drawer's Ask for
  consent. Never in a bulk request: a share names one position.
- **Naming the client.** The email, the page and the confirmation say "a confidential client" unless staff tick Name
  the client; a position whose brief is marked confidential (`app_lm_position.confidential`) refuses it
  (`SHARE_CLIENT_CONFIDENTIAL`). `client_named` keeps the choice; the page names the client only when it is set and the
  search is still not confidential (`ShareTarget.clientNamedOrNull`). The share email never claims nothing was shared:
  visibility starts on.
- **The role takes its own article.** The mockups write "for a {role} role"; the email, the page's sentence and the
  SPA's preview pick "a" or "an" by how the title sounds (`IndefiniteArticle`, mirrored by `consentPreview.withArticle`),
  so an Operations Director is never "a Operations Director".
- **Asking from the person's record still needs the position.** The person-level doors (`consent-requests`,
  `consents/recorded`) ride the pool's `CANDIDATE_POOL_MANAGE`, so a share there also asks the named position's
  `WORK_EXECUTE`, as the position's own door does; the drawer lists only the positions the viewer works.
- **An objection withdraws a yes.** Every stop door (`PersonContactStop`: the privacy page's objection, an emailed stop
  link, the team's Do not contact) withdraws each consent still `GIVEN`, with a `WITHDRAWN` event: a team's stop is
  `RECORDED` / `BY_HAND`, the person's own is `ANSWERED` / `PAGE` (channel `PRIVACY_PAGE`, or `EMAIL` for a stop link
  or one-click Unsubscribe). A Declined answer withdraws in its own words and the
  stop it raises withdraws nothing more.
- **A no hides them from the client (#1488, B12).** A declined or withdrawn share hides the person from every read a
  client seat reaches on that position — list, drawer, photo, Companies grid, talent map, report, export, projects
  list counts, public API and MCP — whatever the team's switch says. The database keeps it: V246's
  `app_lm_project_candidate.client_hidden_reason`, written by triggers when a share's status changes, a restriction
  is set or lifted, or someone is mapped again, and every client read filters on the generated `shown_to_client`.
  Asking again after a no, or the request lapsing, keeps them hidden until a yes (the last answer is read, since a
  re-ask turns the row back to `REQUESTED`). The Pipeline card locks its switch off with "Hidden from {client}" and
  the badge says Said no to sharing · Withdrew sharing; the pipeline row's `clientHiddenReason` is staff-only.
- **The visibility switch warns, never blocks** for someone never asked or not yet answered (grey; B7 and B14 are with
  counsel). In consent mode with share offered, turning a person visible on the
  Pipeline card or the Outreach pane's Client visible switch without a given share consent opens "No consent to share
  with {client} yet" (Ask first · Show anyway · Cancel). Show anyway shows them; the timeline line and the audit event
  then carry `withoutShareConsent: true`. Hiding someone never asks. The Outreach pane's Ask first sends at once in the
  confidential wording; naming the client is the Pipeline card's dialog.
- **Badges.** Each Pipeline card says No consent to share · Consent asked · Consent given. Visibility defaults to on, so
  in a workspace that asks, most cards carry the first until people are asked.
- **The consent register.** Every request and answer as a CSV (name, person id, purpose, position, client named,
  status, asked on and by, answered on and how, valid until, wording version, wording), never a contact detail, formula
  cells defused, refused past `lightmove.export.max-candidates` lines. A standing objection to contact (#1489) is a line
  of its own (`ObjectionRegisterRow`, beside the consents' `ConsentRegisterRow`): purpose "Objection to contact",
  status "Objected", nothing under "Asked on" or "Asked by" since nobody asked, answered on the day it was set, and how
  under "Answered" (on their privacy page, by the stop link in an email, or "Recorded by the team: {colleague}"). The
  door is `do_not_contact_source`, never the reason's words; a position's register carries the objections of the
  people it maps. From Settings (the whole workspace) and the
  position's Advanced menu (that position's shares).
- **The drawer** lists a share row per position the person was asked about, or is on while share is offered.

## Phase 4 (epic #1467): jurisdiction (#1479)

_Superseded by the 2026-12 simplification for screens: the jurisdiction locks Track consent on; the rule below still holds._

- **Where the firm is regulated.** `jurisdiction` on the workspace's privacy row (V267): `uae`, `uae_difc`, `uae_adgm`,
  `eu`, `uk`, `ksa`, `qatar`, `other`, or null until chosen; `PUT /api/v1/workspace/candidate-privacy` takes it, audited
  by name like every other field.
- **Consent mode by jurisdiction (B13).** `JurisdictionPolicy` reads `lightmove.data-protection.consent-mode-jurisdictions`
  (`DATA_PROTECTION_CONSENT_MODE_JURISDICTIONS`, default the UAE's three) and fails the boot on an unknown token. The
  list is the rule when the settings are **read**: such a jurisdiction is in consent mode whatever its row says, so a
  change to the list moves every workspace at once. A save asking for notices there is `CONSENT_MODE_REQUIRED` (409),
  and consent mode needs no firm details there, since nothing is asked of anyone until `readyForConsent`. Settings reads
  `consentRequired` and `consentRequiredJurisdictions`, so choosing one locks the Mode before the save, and on load.
- **The basis is never forced.** Consent mode asks people for consent; it never tells them their details already rest
  on one. The default lawful basis stays the firm's (`PrivacyNoticeWording.basisOf(CONSENT)` would otherwise say "your
  consent" in a notice to people never asked). Should counsel decide otherwise under B13, that is its own change.
- **Where it starts.** V267 sets `UAE` on every workspace whose company country is the United Arab Emirates, and
  `CandidatePrivacySeeding` does the same for a workspace founded since (`WorkspaceFounded`, published in the founding
  transaction under the new workspace's scope, after the flush), beside the firm's name and privacy contact. A firm
  typed in by hand, or elsewhere, starts with no jurisdiction chosen.
- **Self-declared.** The jurisdiction is the firm's own: an admin who picks another leaves consent mode, audited.
  Enforcing one rule on every firm in the UAE would need a jurisdiction an admin cannot change, which item 4 has not
  asked for.
- What reads it: the warnings (#1476), the contact lookup switch (#1480: a jurisdiction on
  `contact-lookup-blocked-jurisdictions`, empty by default since 2026-12-07, holds Find email and Find phone off whatever the
  admin's switch says; `features.md`), and a block-on-grey rule should counsel answer B14 that way.

## Phase 4: the consent record (#1474)

_Superseded by the 2026-12 simplification for screens and proof (a locked note); the record's fields below still hold for stored rows._

Every answer now says who, how, when, for which position and under which notice version (V268).

- **Consent for a position** (`MANDATE`): to be held and considered for one search, a row per position like a share.
  Given, it is live while the position is open and twelve months after it closes (E1): a position already archived
  when the answer is recorded dates it from the archive (`PersonConsentService.afterPositionCloses`); #1475's
  listener dates the rest when a position closes. It holds the person beside keep on file, so it clears the No consent
  recorded warning. It is recorded by hand only for now: nothing asks for it by email yet, and the Settings purposes do
  not offer it.
- **The proof.** `POST /api/v1/candidates/{personId}/consents/recorded` takes `answeredAt` (to the minute; an older
  client's `answeredOn` still reads as noon UTC), `channel` (`email`, `phone`, `meeting`, `message`, `in_writing`;
  `privacy_page` is the page's own), `projectIds` for a position consent (each needing `WORK_EXECUTE`, at most 20), and
  `evidence`: one of the person's own documents (`documentId`, filed under the new category `consent_evidence`) or
  their words (`text`, at most 4,000), never both. A document that proves a consent cannot be deleted from Documents
  while the consent stands (`CONSENT_EVIDENCE_IN_USE`); erasing the person still takes both. The dialog files the
  evidence once, and a retry after a refused record reuses it. The row keeps the last answer's channel, evidence and notice version;
  the event keeps the same as the proof. An answer on the privacy page records `privacy_page` and the version in force.
- **Notice versions.** `GET` and `POST /api/v1/workspace/candidate-privacy/notice-versions` (`CANDIDATE_POOL_MANAGE`,
  `WORKSPACE_MANAGE`): a version name is used once (`PRIVACY_NOTICE_VERSION_TAKEN`), its link becomes the firm's notice
  link, and the publish is audited `WORKSPACE_UPDATED` with `changed=noticeVersion`. From the first version on, the
  version owns the link: the settings read takes it from the latest version, a `PUT` naming another link is refused
  (`PRIVACY_NOTICE_LINK_VERSIONED`), and the card shows it read-only, so a version always means one text.
  *Who is on an older one*: Candidates → Show → On an older notice (`view=notice_outdated`) lists everyone told under
  a version that is not current, or before the first was published; Settings counts them the same way. Every telling — privacy email,
  first outreach email, marked by hand, consent request — records the version in force on the person
  (`app_lm_person.privacy_notice_version`), and a refused email puts the previous one back. Settings lists the
  versions and how many people were last told under an older one.
- **The register** gains How, Evidence (which kind, never the file's name or their words) and Notice version.
- **Drawer.** A Considered for: {position} row per position answered for, and under each answered row its proof: the
  hour for one recorded by hand, how, the evidence, and the notice version, marked older when replaced.
- **Deviation from the mockup:** evidence is a file or their words; the mockup's "an email from their conversation" is
  not offered, since the conversation ledger is `outreach`'s, which depends on `candidate` (uncava-design#31 updated).

## Phase 4: the consent clocks (#1475)

_Superseded by the 2026-12 simplification for screens (the chip replaces the standing pill); the clocks below still drive the retention review._

Counsel's statuses (E1) as one colour per person, and the day the retention review lists them from.

- **The standing** (`ConsentStanding`, `ConsentStandingTone`): red (Do not contact), dark green (a keep-on-file consent
  in force), light green (a consent for a position in force), orange (asked and not answered, 3 months from the request:
  a request lapses at 30 days, B8, but still holds the person until then), grey (nothing). A declined or withdrawn
  answer holds nobody, so it is grey. The latest clock wins: grey runs 6 months from the last touch (activity other than
  consent lines, their adding, an admin's keep), dark green to its date, light green while the position is open and
  then 12 months, orange 3 months from the last unanswered ask. The drawer reads it as `privacy.standing`
  (`{tone, reviewFrom, heldWhileOpen}`), staff-only like the rest of the block, and draws the pill with "Listed for
  review from …" or "Not listed for review while their position is open".
- **The position's close.** `PositionCloseConsents` hears `ProjectArchived` (now carrying `archivedAt`) and sets
  `valid_until = archivedAt + 12 months` on that position's given consents, in the archiving transaction; a new
  `ProjectRestored` clears it again on any still in force. The daily scan expires them when the date passes, as any
  other consent.
- **The review.** `CandidateRetentionService`, in consent mode with data protection on, lists anyone untouched for 6
  months (`ConsentClocks.NO_CONSENT_MONTHS`) instead of the workspace's period, unless a keep-on-file or position consent
  is in force or an unanswered ask is under 3 months old, and as before never anyone on a live position. It lists;
  nothing is deleted on a clock. `GET /workspace/retention` gains `consentClocks`; while it is true the Candidate
  retention card says each person's consent sets their clock, and the clocks themselves are listed on
  `uncava.com/docs/privacy/data-and-retention-settings#in-consent-mode`.

## Phase 4: the Valid consent filter and the warnings (#1478, #1476)

_Superseded by the 2026-12 simplification for the filter (one Consent filter); the warnings below still hold._

- **Valid consent** (Candidates → Filter, consent mode only): `GET /api/v1/candidates?consent=` repeats `keep_on_file`,
  `mandate`, `share_with_client`, `marketing` or `none`. A purpose matches anyone with a consent for it given and not
  past its date; `none`, anyone with none in force. It is one more fixed fragment in `PersonPoolQuery`'s `WHERE`, every
  value bound, under the same workspace fence as every other filter; an unknown token is `VALIDATION_FAILED`.
- **The Consent column** (hidden until the Columns menu shows it): each row's `consentTone`, the standing's colour
  (#1475), computed from the page's people's consents in one read; red is their objection alone, as the Declined
  filter reads it, never a colleague's do not contact. Null while data protection is off. Like every
  consent, it rides only the staff Candidates rows, never `CandidateResponse`.
- **Warn, never block (B7, B14).** Adding someone to a position from Candidates (one person or a selection) says how
  many of those it adds haven't agreed to be considered for this role or for all roles: no consent, an ask unanswered, or
  a yes for named roles only (a role's yes can only be recorded on a position they are already on, so it never covers a
  new one); a yes for all roles never warns; a CV in the drawer's upload tray says the same,
  with Ask for consent beside it. Nothing waits on an answer. Both read what the screen already holds (the row's tone,
  the drawer's standing), so no consent reaches a read a client seat makes.
- **Not warned (yet):** adding an executive from a position's own Add executive, the import, the extension, and a CV
  uploaded from a position's executive drawer. Those screens read `CandidateResponse`, which a client seat shares, so
  the warning needs a staff-only read of its own there: #1588.

## Phase 4: the renewal email's own words (#1477)

_Superseded by the 2026-12 simplification for screens (the Reminder email, a fixed 30 days, Yes, keep me · Let it end); the template below still holds._

- **Settings → Data & retention → Candidate privacy → Renewal email** (`WORKSPACE_MANAGE`): the firm writes the subject
  and the message of the renewal email Uncava sends `consent_renewal_days` before a keep-on-file consent ends. A live
  preview fills the variables with sample values; Reset to Uncava's wording deletes the firm's.
- **Variables:** `{{firstName}}`, `{{firmName}}`, `{{agreedOn}}`, `{{endsOn}}`, `{{months}}`. Any other `{{name}}` is
  refused at save (`VALIDATION_FAILED` on the field), so a renewal never goes out with a hole in it.
- **The frame stays Uncava's:** the firm named as responsible (sender and footer), the Choose your answer button, the
  notice and rights line ("This link works until …. Our privacy notice …. Questions go to …"), and How Uncava handles
  your details. None of it is stored with the words, so no edit can remove it. Every paragraph is escaped like any value.
  The frame also says how AI is used (#1481): `AiDisclosure.SENTENCE`, a paragraph of its own before the button.
- `GET`, `PUT` and `DELETE /api/v1/workspace/privacy-email-templates/consent_renewal`; the table is
  `app_lm_workspace_privacy_email_template` (V270), one row per workspace and kind, no row being Uncava's words. Each
  edit and reset is audited `WORKSPACE_UPDATED`, `section=privacyEmailTemplate`, by what changed, never the words.
- Uncava's default wording is the renewal email as it has always read (`client-message-templates.md` A.5 on the
  alignment branch).

## 2026-12 simplification (V280)

- **Four answers, one switch.** Track consent replaces the mode; a firm's months for "all roles" stay 12/24/36, and
  renewal is asked a fixed 30 days before the end. `all_roles` keeps them on file (a fresh yes never shortens a running
  one) and says yes to any position named; `this_role` is MANDATE per position, while it is open and 12 months after
  it closes; `declined` is their objection, hiding them from every client; `none` clears a yes recorded by mistake
  (status `CLEARED`), which every clock, the erasure pass and the retention review read as never answered. It clears
  a yes to all roles and the yes on each position it names (the caller must work each one); a position left unnamed
  keeps its own yes.
- **One request.** `POST /candidates/{id}/consent-requests` with no purposes asks about the position in `projectId`
  (all roles, this role only, or no) or, without one and in bulk, about future roles (Yes – keep me for future roles · No – please don't contact me). The email offers each
  answer as its own equal link (`?answer=<choice>`); the page shows it, and only `POST …/consents {"choice"}` records
  — a mail scanner opens every link. The page reuses `ConsentChoiceAnswer`, the mapping a colleague's choice uses,
  proved by the page itself (via `PAGE`, channel `PRIVACY_PAGE`, the words and their version `2026-12-06`), no note.
  *This role only* on a position ask also answers its future-roles half as `DECLINED`, so nothing waits or lapses as
  unanswered. A No or Let it end sends no email. Asked in the older per-purpose words (`2026-12-02`), a link still answers per purpose.
- **Renewal:** "Yes, keep me" renews from the current end; "Let it end" closes the request and records nothing but an
  audit line. A renewal is the request the daily scan sent (`REQUESTED` by `SYSTEM` on the link).
- **Candidates filter** `consent=` is now `all_roles`, `named_roles`, `asked`, `declined` or `none`, ranked as the
  drawer's standing reads (a no outranks a yes; `CLEARED` and `EXPIRED` are none). #1478's tokens still answer for a
  release: `keep_on_file` and `marketing` as `all_roles`, `mandate` and `share_with_client` as `named_roles`.
- **Register:** Evidence names the kind of proof — "Note", "Note · 2 files", "2 files", "Their page" — never the
  note's words; Recorded by names the colleague, or "The person".
- **Manage link:** takes `{choice}` too, and only narrows (`this_role`, which also withdraws keep on file) or says No
  (`declined`, their objection).
- **Kept for one release:** per-purpose request bodies and emails, the page's `answers` body (links asked in the older
  words), the `privacyMode` setting beside `trackConsent`, and the three consent quick views (no screen offers them).

### Screens

- **Settings → Data & retention → Candidate privacy:** Track consent ("Save your firm's details first." until they
  are; "Required in the UAE, so it stays on."); with it on, Consent for all roles lasts (12, 24 or 36 months), one line
  on how long each answer lasts, the Reminder email ("Sent once, 30 days before all-roles consent ends", Edit reminder
  email) and the consent register. The Mode, the purposes, Valid for and Ask again are gone.
- **The consent popup** (`ConsentPopup`), from the drawer's header chip, a Positions-tab chip, a Pipeline mark or ⋯,
  the executive drawer's consent button, the Details rail's Consent row, a no-consent warning or the UAE prompt: the
  answer now (See proof, Renew), then Yes · all roles · Yes · this role only (outside a position Yes · only some roles,
  ticking their positions the viewer works on, open first, with Select all; the server refuses any other) · No consent yet · Declined, none pre-selected; a yes to this role only or some roles ends a yes for
  all roles ("Their yes for all roles ends."), the same rule as the privacy page (B22); the proof in the note composer (Note · Call ·
  Meeting · Email · LinkedIn · WhatsApp, When it happened, Insert picture, Attach file, an email reply's Quote it); Email
  {name} a copy (never for Declined); Save off until the note holds something; History; Ask by email instead. It saves
  through `PUT /candidates/{personId}/consent`.
- **The proof** is a note on Notes tagged Consent · all roles / this role only / declined, locked while the answer
  stands ("Proof of consent, kept while the answer stands"): the note and files a consent row names now, given, or
  refused while the objection holds; a later answer or a clearing frees the one before; its pictures and files are Consent evidence under
  Documents, drawn through an authorised fetch. Activity reads "recorded consent" with See proof.
- **Candidates:** the header chip replaces the Privacy box; the Consent column and one Consent filter (All roles ·
  Named roles only · No consent yet · Asked, waiting · Declined) replace Valid consent and the three Show views; the
  selection bar's Ask for consent asks about future roles.
- **A position** (`GET /projects/{projectId}/consents`): each Pipeline card's mark beside the client-visible eye,
  Declined locking the eye off (Hidden from {client}); the peek drawer's consent button beside the stage; the full
  view's Consent row under Client visible. Only where consent is required does turning someone with no answer visible
  ask first (No consent from {name} yet: Cancel · Show anyway · Record consent). Outreach's Candidate pane: a chip.
- **The privacy page:** equal answer buttons, none picked (the email's `?answer=` only pre-selects one); a pick shows
  "You chose: …", what it means, one Confirm and Change my answer. A manage link shows the answer in force and Change
  your answer (this role only, or No), each asked once more.

## Left open

- The emails' footer is the shared on-behalf footer ("Sent by {firm} with Uncava"), not the mockup's "{firm} is
  responsible for your data. Sent by Uncava, the software they use." — changing it changes the privacy notice too.
- The bulk dialog cannot say who will be skipped before it sends (the mockup's "{n} will be asked · {n} skipped");
  it says who was, after.
- The Ask dialog does not pre-tick the share purpose, as the mockup does: sharing is a separate act for one position.
- Marketing consent is recorded only; nothing sends marketing.
- Phase 4 (epic #1467): warn-only stands until counsel answers B7; the doors not yet warned (Add executive, the
  spreadsheet import summary, the extension) are #1588.
