# GDPR: candidate privacy notices and the lawful basis (#923, #1267 phase 1)

Step 6 of epic #917. Every person a workspace holds was sourced, never asked, so the firm (the controller) owes them
an Art. 14 notice within a month, or at the first contact, and a recorded lawful basis, which is always the firm's
default (the 2026-12 simplification removed the per-person picker: the ICO expects the basis fixed, never switched).
This piece lets a firm record both and send the notice through Uncava in its own name. #924 adds the footer every outreach email ends with, its
link to stop emails and the one-click `List-Unsubscribe` header (below, "Outreach footer and opt-out").

Everything here sits behind `DATA_PROTECTION_ENABLED` (`lightmove.data-protection.enabled`) like the other people
controls, and is staff-only: it never reaches `CandidateResponse`, the talent map, the report, the public API or MCP.

| Piece | Where | Migration |
|---|---|---|
| The firm's privacy details | Settings → Data & retention → Candidate privacy | V218 |
| Send privacy notice, one or many | the drawer's ⋯, the Candidates selection bar | V218 |
| Mark as notified | the drawer's ⋯ | V218 |
| The public page a notice links to | `/privacy/:token` | V218 |
| Uncava's standard notice, the firm's notice until it links its own ([hosted-privacy-notice.md](hosted-privacy-notice.md)) | `/privacy-notice/:key` | V285 |
| Not notified view (Filter → Show) | Candidates | V218 |
| The outreach footer, its stop link and one-click unsubscribe (#924) | every sequence step and consultant's own email | V220 |

## The firm's details

`app_lm_workspace_candidate_privacy`, one row per workspace: the firm's legal name (named as controller), its privacy
contact (replies go there), its own notice link (https only; blank means Uncava's standard notice where the deployment offers it, V285), and the
default lawful basis (`LEGITIMATE_INTEREST` unless an
admin picks `CONSENT` or `CONTRACT`).

- `GET /api/v1/workspace/candidate-privacy` (`CANDIDATE_POOL_MANAGE`) and `PUT` (`WORKSPACE_MANAGE`).
- A change is audited `WORKSPACE_UPDATED` with `section=candidatePrivacy` and `changed` naming the fields that moved,
  never their values. A save that changes nothing records nothing.
- No notice is sent until the name, the contact and a notice to link are set (`CANDIDATE_PRIVACY_NOT_SET_UP`). The
  notice every email links is the firm's own (its version recorded automatically on save, V286), or else Uncava's standard notice in its
  name ([hosted-privacy-notice.md](hosted-privacy-notice.md)) where the deployment offers it
  (`PRIVACY_STANDARD_NOTICE_ENABLED`, off until counsel signs off its text). With it on, a link is never what holds a
  notice back.
- **The version recorded.** A person told under the standard notice records its edition (`StandardNoticeEdition`,
  `uncava-2026-12`) as their notice version, and `currentNoticeVersion` on their privacy record answers the same for a
  firm on it. Neither is null there by design: the edition is which text they were told under.
- **Filled in from the start.** A new workspace's row is written at founding (`CandidatePrivacySeeding`, on
  `WorkspaceFounded`): the workspace's name as the legal name and the founder's address as the privacy contact, so the
  first outreach email already names the firm. Signup's Back renames a legal name nobody has changed
  (`WorkspaceRenamed`). V284 filled the same two for every workspace already here, from its earliest-joined active
  admin, leaving any saved value alone. Most recruiting platforms do the same: they take the account's company name and
  do not ask for separate legal fields before sending. Where the standard notice is offered it is the link, so a
  new firm can send notices, and its first outreach email tells people, from day one.
- The row goes with the workspace's purge (`WorkspacePurgeTables` finds it by its `workspace_id`).

## A person's lawful basis and notice record

`app_lm_person` gains:

| Column | Meaning |
|---|---|
| `lawful_basis` | null, the workspace's default; no screen sets it since the 2026-12 simplification (a value recorded before still reads, until the follow-up release drops the column) |
| `lawful_basis_set_by`, `_set_at` | who and when, kept only while a basis is recorded |
| `privacy_notified_at`, `privacy_notice_channel` | when the person was last told, and how: `PRIVACY_EMAIL`, `OUTREACH_EMAIL` (#924), `MARKED_BY_HAND` |

- `PUT /api/v1/candidates/{id}/lawful-basis` `{"lawfulBasis":"consent"}`, or `null` for the default: no screen calls it
  since the 2026-12 simplification; removed with the column.
- `POST /api/v1/candidates/{id}/privacy-notice/marked` `{"notifiedOn":"2026-03-03"}`: told another way. Only the day is
  kept, never what was said. A later telling never winds the date back.
- Each is a timeline line (`LAWFUL_BASIS_CHANGED`, `PRIVACY_NOTICE_MARKED`) and an audit event by id.
- The drawer reads both through `PersonRecordResponse.privacy`.

## Sending a privacy notice

- `POST /api/v1/candidates/{id}/privacy-notice` for one person, `POST /api/v1/candidates/bulk/privacy-notice` for up to
  500. A single send refuses with the reason; a bulk send skips and names who it could not reach.
- **Skipped:** no email on file, do not contact, processing restricted, suppressed, sent a notice in the last 14 days,
  or the workspace's daily cap reached (`lightmove.data-protection.privacy-notices-per-day`, 500).
- **The email** goes through Uncava's own sender (Resend), shown as "{firm} via Uncava" from `EMAIL_PRIVACY_FROM` (#1493; blank, so `EMAIL_FROM`), with
  `reply_to` the firm's privacy contact. It names the firm as controller, where the details came from
  (`PrivacyNoticeWording`, by the person's first door), the basis, how AI is used (#1481, below), the firm's notice
  link, and a button to the person's page. It is sent after the transaction commits, off the request thread (`PrivacyNoticeMailer`, an `@Async`
  after-commit listener of `PrivacyNoticesQueued`), so a bulk send of 500 answers without waiting on the provider.
- **The record:** a row in `app_lm_person_privacy_link` (the link's token stored as SHA-256 only, valid 30 days, who sent
  it), `privacy_notified_at` set with `PRIVACY_EMAIL`, a `PRIVACY_NOTICE_SENT` line and a `PERSON_PRIVACY_NOTICE_SENT`
  audit event. The address it went to is never recorded beside it.
- **A refused send is undone on the record (V219):** the link row gets `failed_at`, the person goes back to how they
  were told before it (unless a colleague has marked them told since), a `PRIVACY_NOTICE_FAILED` line and a failed
  `PERSON_PRIVACY_NOTICE_FAILED` audit event. They are back in *Not notified*, and the 14-day skip no longer blocks a
  resend. The refused row still counts against the daily cap.
- **The cap holds under concurrency:** each send takes a transaction-scoped advisory lock on the workspace before it
  counts the day's notices or reads who was told, so two sends at once can neither pass the cap together nor both
  send to the same person.

## The public page

`/privacy/:token`, read with no session. The token's hash is resolved to its workspace by
`app_lm_resolve_person_privacy_link` (V189's idiom), and everything else is read under that workspace's fence.

- `GET /api/v1/privacy/links/{token}`: the firm, its contact and notice link, the basis, the first door, when the person
  was first held, and the **kinds** of data held (`name_and_role`, `career`, `work_email`, `notes`, …). Never a value,
  and never the person's name: a link can be forwarded.
- `POST …/objection`: do not contact ("Objected through their privacy page") and the suppression list as `OBJECTED`,
  in one transaction. A `PRIVACY_OBJECTED` line, a `PERSON_OBJECTED` audit event with no actor, and a bell and an email
  to every admin. Asking twice changes nothing.
- `POST …/requests` `{"kind":"copy"|"deletion"}` (an objection goes to `…/objection` alone; `objection` here is a
  `VALIDATION_FAILED`): a `PRIVACY_REQUEST_RECEIVED` line and a bell and email to every admin
  (`COPY_REQUESTED`, `DELETION_REQUESTED`). Nothing is exported or deleted from here: an admin answers through the
  subject access export (#919) or the erasure (#918). The same request within a day tells nobody again.
- Rate-limited per IP and token (`privacy-page-opens-per-minute` 30, `privacy-page-requests-per-hour` 10). An unknown
  token is `NOT_FOUND`. An expired one shows only the firm to write to, yet still takes an objection, a stop and a
  copy or deletion request (a right to object outlives a link's date); only a consent answer closes with it
  (`PRIVACY_LINK_EXPIRED`, 410). An expired link opened with `?action=opt-out` shows the stop's own confirmation.
  A link is kept with the person until erasure, so an old or forwarded email can still file these. That is safe by
  construction: a stop only ever narrows contact, and a copy or deletion request acts on nothing by itself. It tells
  the admins, who answer through the export (#919) or the erasure (#918) and verify who is asking before data leaves.
  The per-link and per-IP limits hold for every age of link.

The admins' notifications share one Settings → Notifications switch (`privacy_request`), offered to admins alone, and
are emailed on their own rather than waiting for the digest: each has a month's deadline.

## Outreach footer and opt-out (#924)

Every outreach email — a sequence's first email, each follow-up, and a consultant's own email — ends with a fixed
block, after the signature: "{firm} holds your professional details, which came from {first door}. Our privacy notice ·
Stop emails from us". With the legal name cleared it names the workspace instead ("Meridian Search holds …"), so
no email goes without the firm named. Nobody can edit it out.

- **Added as the email leaves, never stored.** `OutreachSendService.prepare` and `OutreachMessageSendService.prepare`
  ask `OutreachPrivacyService.footerFor`, which mints the email's own `OPT_OUT` link (a row in
  `app_lm_person_privacy_link`, valid 12 months, `sent_by` the sender) in the prepare transaction. `PreparedSend` /
  `PreparedOwnSend.outgoing()` append it and the headers just before the gateway; the ledger keeps the body alone, so
  the conversation and a reply's quote never show it. The mailbox's test email gets none.
- **"Our privacy notice"** opens the firm's notice link, else the person's privacy page. **"Stop emails from us"**
  opens `/privacy/{token}?action=opt-out`, which asks once ("Stop emails from {firm}?"): a link a mail scanner fetches
  never opts anyone out.
- **One-click unsubscribe (RFC 8058).** `List-Unsubscribe: <{base}/api/v1/privacy/links/{token}/opt-out>` and
  `List-Unsubscribe-Post: List-Unsubscribe=One-Click`, so Gmail and others show their own Unsubscribe. Written by
  Gmail's raw message (`RawEmail`) and by Nylas's `custom_headers`. **Not by Microsoft:** Graph's
  `internetMessageHeaders` takes only `x-` names, and Nylas documents that it cannot add `List-Unsubscribe` for a
  Microsoft account either, so a Microsoft mailbox's emails carry the footer's link alone. A MIME-built draft might
  carry it, but Graph does not document that non-`x-` headers survive the send; not attempted.
- **`POST /api/v1/privacy/links/{token}/opt-out`** (public, no body, answers 200): do not contact ("Opted out by
  email"), the suppression list as `OBJECTED`, a `PRIVACY_OPTED_OUT` line, a `PERSON_OPTED_OUT` audit event with no
  actor, and `used_at` on the link. In the same transaction outreach's `OutreachOptOutStop` stops every live run on the
  person as `OPTED_OUT` and fails every email still waiting to go (one already taken by the dispatcher meets do not
  contact at its send-time check). An objection from the privacy page does the same. Only a link's first use is
  recorded, so a mail app posting twice tells nobody twice. All three doors are one code path, `PersonContactStop`,
  and every one of them also withdraws any consent still `GIVEN` (the audit event counts them, `consentsWithdrawn`),
  so a client stops seeing the person at once. The register records how: their page as `PAGE`/`PRIVACY_PAGE`, a stop
  link or one-click Unsubscribe as `PAGE`/`EMAIL` (their own act, from their inbox), the team's as `BY_HAND` with no
  channel (`ContactStopKind`). Rate-limited per link (10 an hour) and per IP (1,000 an
  hour: a provider posts for many people from one address).
- **Who hears of it:** the person's owner, else whoever sent the email, by a `CANDIDATE_OPTED_OUT` bell under the
  bounced switch. The drawer reads `privacy.optedOutAt` while do not contact stands.
- **The first email tells them.** A send whose footer carried the firm's details (name and contact set; the link is
  its own notice or the standard one) records a person never told before as notified by `OUTREACH_EMAIL`, with a `PRIVACY_NOTICE_SENT` line and audit
  event. Someone already told keeps their telling. The last-resort path that records a delivered email when its own
  record failed (`claims.recordDelivered`) records the telling too, in its own transaction.
- **Previews.** Add to sequence and the composer read the footer's sentence (`privacyFooter` on
  `EnrollmentCandidateResponse` and `ConversationComposerResponse`) and draw it read-only under the email.
- **The team's door (B16, #1489).** Replies are never read for "please stop". A consultant who reads one, or hears it
  on a call, sets the drawer's **Do not contact**: while data protection is on that is the person's objection, after a
  confirm dialog. `PUT /api/v1/candidates/{id}/do-not-contact` then runs `PersonContactStop` with the colleague as
  actor (`recordedByTeam`; the page's door is `objectedOnPrivacyPage`, the link's `optedOutByLink`): do not contact
  ("Objected when contacted, recorded by the team", replacing any earlier reason of the team's; the request's own
  `reason` is ignored) with `do_not_contact_source` naming the door, the suppression list as `OBJECTED`, an
  `OBJECTION_RECORDED` line, a `PERSON_OBJECTION_RECORDED` audit event, and `PersonPrivacyRequested(OBJECTION)` with
  the actor, so every run stops now as `DO_NOT_CONTACT` and every admin but the actor gets the `PERSON_OBJECTED` bell.
  Its email is the team's own ("A candidate asked not to be contacted": the colleague recorded it), never the privacy
  page's. Clearing it while the suppression list holds them as `OBJECTED` is refused (`PERSON_OBJECTION_HELD`, 409):
  outreach reads do not contact, not the list, so clearing would reopen contact. An admin removes the entries in
  Settings first; an entry for another reason (`erased`, `manual`) holds nothing. Once no entry matches them (their
  address or profile changed), an objection's do not contact is cleared by `WORKSPACE_MANAGE` only. An admin's
  `objected` entry and the restriction dialog's tick run `recordedByTeam` on everyone the entry matches. With the switch off, the button is
  the team's own flag as before. All three doors' timeline lines are the person's, read under Contacts on every
  position.
- Off with `DATA_PROTECTION_ENABLED`: no footer, no headers, no link minted.

## Stop link on every privacy email

Every email the firm sends a candidate through Uncava (notice, consent request, purpose and share requests, renewal,
confirmation) ends with "Stop emails from us" in the on-behalf footer (`EmailRenderer.STOP_EMAILS_LABEL`, the
outreach footer's same words) and carries the same RFC 8058 `List-Unsubscribe` / `List-Unsubscribe-Post` headers,
written by `ResendEmailSender` from `EmailMessage.oneClickUnsubscribeUrl`. `CandidateStopLinks` mints the email's own
`OPT_OUT` link (12 months) in the queueing transaction; `PrivacyEmailBudget` does not count it. `renderPrivacyMail`
refuses to render without one, and staff, sign-in and account mail never carry it. The consent wording is untouched.

## How AI is used (#1481, C4)

DIFC Regulation 10 asks that a notice say AI processes the person's data, and why. One sentence,
`core/email/constant/AiDisclosure.SENTENCE`, says it in every privacy email (a paragraph of its own before the button in the
notice, the consent request, the share request, the renewal and the confirmation) and under **How we use AI** on
`/privacy/:token`; the SPA's previews read the same words from `privacy/lib/aiDisclosure.ts`, which
`aiDisclosure.test.ts` holds to the server's. It claims only what the C5 controls make true:
AI drafts, a person reviews everything it drafts, and no decision is made by AI alone (`dpia.md`, UAE addendum).
`ConsentWording.VERSION` moved to `2026-12-02`, so answers given from now record the new wording. The outreach footer
stays one sentence and links the notice, which carries the line. **Draft wording: counsel reviews it** (C4).

## Uncava's own notice to executives (#1490)

ContactOut confirmed Uncava is an independent controller of the profile data it returns (decision B6), so Uncava owes
those people a notice of its own: a public page on the website (decision B2), written by counsel.

- **Configuration.** `LEGAL_CANDIDATE_NOTICE_VERSION` and `LEGAL_CANDIDATE_NOTICE_URL` (`lightmove.legal.*`,
  `LegalSettings`), set together or neither, an https link. Blank until counsel publishes the notice: nothing links
  it and nothing is recorded. `deploy.yml` passes them from the environment's variables of the same names, as it does
  the DPA pair; production points at the privacy policy's executives section.
- **Where it is linked.** Every email a candidate receives: the firm's on-behalf footer ("Sent by {firm} with
  Uncava · How Uncava handles your details", `EmailRenderer`) on privacy notices, consent and share requests,
  renewals and confirmations; the outreach footer between Our privacy notice and Stop emails from us; and the public
  `/privacy/:token` page (`PrivacyPageResponse.uncavaNoticeUrl`), live and expired, whether or not the firm has named
  itself. The previews draw it from
  `GET /api/v1/data-protection/config` (`candidateNoticeUrl`).
- **What is recorded.** `app_lm_person.uncava_notice_version` and `uncava_notice_sent_at` (V247), written by
  `UncavaNoticeRecords` only once an email carrying the link was delivered: outreach inside its send, the mailers
  after the provider took it, in a transaction of their own once the refusal records have committed, so neither can
  roll the other back. A refused email records nothing, and a later delivery never winds the record back. The version
  must fit the column (32 characters, checked at boot). The subject access export carries both, with the rest of the
  person row.

## Not notified

The Candidates view `not_notified` (Filter → Show): held more than 30 days and never told. It is a list to act on, not a rule:
nothing sends a notice on its own.

## Data protection of the feature itself

| Table | Retention | Subject access export |
|---|---|---|
| `app_lm_workspace_candidate_privacy` | while the workspace exists | not a person's |
| `app_lm_person_privacy_link` (notices and opt-out links) | with the person (cascade on erasure) | `privacyNotices`, without the token hash |

The person's new columns are exported with the rest of their record.

## Left open ⚖️

- Whether pure mapping (filed, never contacted) claims Art. 14(5)(b), or a notice must go automatically within 30 days
  (`governance-decisions.md` B2). Nothing sends one automatically today.
- Consent per purpose and share-with-client: built as #1267 phases 2 and 3, in
  [consent-requests-1267.md](consent-requests-1267.md).
- Privacy mail has its own address but not its own domain (#1493, B15): every email
  `EmailRenderer.renderPrivacyMail` renders (notice, consent request, share request, renewal, confirmation) leaves
  from `EMAIL_PRIVACY_FROM`, `privacy@uncava.com` in production since 2026-12-06. That is one domain shared with
  sign-in mail, by decision of 2026-11-26 (`governance-decisions.md` B15).
- A consent basis with no consent recorded only warns (#1267, `governance-decisions.md` B7); nothing is blocked on it.

## Testing locally

1. `npm run dev` with `DATA_PROTECTION_ENABLED=true`. Mail goes to the API console.
2. As an admin, fill in Settings → Data & retention → Candidate privacy.
3. File someone with an email on a position, open them under Candidates → Contact → Privacy, and Send privacy notice.
4. Copy the `/privacy/…` link from the console's email and open it in a private window: object, or ask for a copy.
5. The admin's bell shows the request; the person is marked do not contact after an objection.
6. For #924: start a sequence on someone, let the dispatcher send step 1 (the console shows the email with its footer
   and the `List-Unsubscribe` line), then `curl -X POST -d List-Unsubscribe=One-Click {that URL}`: the run reads
   Stopped · Opted out, and the owner's bell says so.
