# Validation matrix

What every form checks, where it checks it, and what the user sees when a value is refused. This is QA's checklist
for issue #858: every row is a case to try. Update the rows a change touches in the same PR.

**Columns:** *Client* is what the screen stops before sending. *Server* is the request DTO or the service; it is the
rule that counts. *Shown as* is where a server refusal lands: **field** (under the input), **banner** (the form's
`FormError`), **toast**, or **rail** (the brief's save status).

## How every refusal reaches the user

| Case | API answer | SPA |
|---|---|---|
| Bean Validation on a body (`@Size`, `@NotBlank`, `@Email`, …) | 400 `VALIDATION_FAILED`, `fieldErrors: {path: message}` | `fieldErrorsFrom` puts it under its input; anywhere else `messageFor` reads "Field label: message" |
| A field the request does not take | 400 `VALIDATION_FAILED`, `fieldErrors: {path: "This request does not take that field"}` | as above. `lightmove.web.refuse-unknown-request-fields: false` is the kill switch |
| A value of the wrong shape (unknown enum token, bad date, text for a number) | 400, `fieldErrors: {path: "Not a valid value"}` | as above |
| Malformed JSON | 400 "Request body could not be read", no field | banner or toast |
| An enum token a service parses (`ApiValueEnum`) | 400 "That is not a valid *label*" | the sentence itself |
| A value too long for its column, or a number out of range | 400 `VALIDATION_FAILED`, no field named (the driver reports a column, not a request path); logged at warn, since validation missed it | generic sentence |
| A CHECK the database refuses | unchanged: 409 `CONFLICT` — the server writes values no caller chose, so a broken CHECK is ours | generic sentence |
| JSON body over `lightmove.web.max-json-body-size` (2 MB) | 413 `REQUEST_TOO_LARGE` | "That request is too large" |
| A multipart part missing | 400 `VALIDATION_FAILED` | generic sentence |
| Autosave refused | a 4xx is **not** resent; a 5xx, 408, 429 or network failure is resent after 2 s, 5 s, 15 s | toast once, rail reads error with Retry |

Every number typed into a `FigureInput` stops at 15 digits — past that a JavaScript number no longer holds what was
typed. Chips typed into a `TagListInput` stop at the server's item length where the screen passes `maxItemLength`.

## Screens

Rows marked ☐ are open in #858; a PR that closes one ticks it and states the rule.

### Auth and onboarding
| Field | Client | Server | Shown as |
|---|---|---|---|
| Sign-in email (step one of `/login`) | trimmed, email; no account is looked up, so the password step always follows | — (sent with the password) | field |
| Sign-in password | required | `@NotBlank`; every failure one `INVALID_CREDENTIALS`, one timing | red line under Sign in: "Invalid email or password. Please try again." |
| SSO work email (`/login/sso`) | trimmed, email | normalised, `@NotBlank @Email @Size(255)`; 10 a minute (`RATE_LIMITED`); every address `SSO_NOT_CONFIGURED` until single sign-on ships | field, red line under Continue |
| Forgot-password email | trimmed, email | normalised, `@NotBlank @Email`; 3 an hour (`RATE_LIMITED`); an unknown address the same 202 | field, red line under Send reset link |
| Signup full name | 1–160 | `@NotBlank @Size(160)`, trimmed | field |
| Signup email | trimmed, email | normalised, `@Email @Size(255)`, work domain, MX | field; a refusal no field owns, red line under Continue |
| Signup password | 8+, a digit, ≤ 72 bytes | same; bytes in `PasswordPolicy` | field |
| Signup terms | an unticked box, required | `@AssertTrue` | under the box |
| Invite accept terms | an unticked box, required | `@NotNull @AssertTrue` | under the box |
| Provider sign-in terms (`/signup/terms`) | an unticked box, required | `@NotNull @AssertTrue`; a spent, replaced or late hold `REGISTRATION_EXPIRED` | under the box, banner |
| Updated terms sheet | an unticked box, required | the version shown must be the current one (`TERMS_VERSION_OUTDATED`) | under the box, banner |
| Founding DPA | an unticked box, required only where the deployment names an agreement; never when editing | `dpaAccepted` true where `lightmove.legal.dpa-version` is set (`DPA_ACCEPTANCE_REQUIRED`) | under the box, banner |
| ☐ Invite accept full name | 1–160, not trimmed | `@NotBlank @Size(160)` | banner |
| ☐ Invite team rows | email per row, an address listed once, no cap | `List<@Valid InviteRequest>`, at most 50 a request; no role is MEMBER; a repeat is one invitation; every row checked before any is sent; seats (an invoiced workspace, `SEAT_LIMIT_REACHED`) before the hourly budget, so a batch refused for seats spends none; per hour, 100 addresses a workspace and 5 sends an address across workspaces (`RATE_LIMITED`) | row (client), banner, row unnamed (server) |
| ☐ Invitation resend | — | the outstanding invitation only (`NOT_FOUND` once accepted or withdrawn, and the row re-reads); a lapsed one takes a seat again (`SEAT_LIMIT_REACHED`); the hourly budget; a refused email `INVITATION_EMAIL_NOT_SENT` | toast |
| ☐ Roster role change | one staff role, from the picker | staff roles only, `@NotEmpty`, no null entry (`VALIDATION_FAILED`); CLIENT refused; a CLIENT role the member already holds is kept; the last admin kept (`LAST_ADMIN`) | toast |
| ☐ Organisation name | trimmed 1–160, no `maxLength` | `@NotBlank @Size(160)` | banner |
| Sign-in code (two-factor step) | six digits, spaces dropped; a recovery code instead is 16 Base32 characters, hyphens, spaces and case forgiven | `@NotBlank @Size(32)`; six digits within one 30-second step of now and after the last one used, or an unused recovery code; every refusal `MFA_CODE_INVALID`, counted towards the lock | banner |

### Settings
| Field | Client | Server | Shown as |
|---|---|---|---|
| ☐ Default region | select | unchecked | toast |
| Default currency | select over the served list (`GET /currencies`); a stored code stays offered | ISO 4217 (`@CurrencyCode`) | toast |
| ☐ Persona chips | ≤ 20 items, no item length | ≤ 20 × 96/160/64 | toast |
| Profile timezone | Automatic (empty, sent as null) or one of the fixed 42 (`lib/datetime/timeZones.ts`); a zone saved before the list stays offered, marked "no longer offered" | `@Size(64)`, null is Automatic; a new choice must be on `data/time-zones.json` (`StandardTimeZones`, `VALIDATION_FAILED` on `timezone`); one saved before saves unchanged | field |
| Profile date format / time format | Workspace default (null) or one of the 5 shapes / 2 clocks | `DateFormatStyle` / `TimeFormatStyle`, null keeps the workspace's; anything else a 400 | field |
| Device time zone (sent by the browser) | this browser's zone, once per zone per tab | `@NotBlank @Size(64)`; any region zone the JDK knows or `UTC`, never an alias like `EST` (`VALIDATION_FAILED` on `timeZone`); rate-limited | not shown |
| Workspace default time zone | one of the fixed 42, opening on the country's; equal to it sent as null | `@Size(64)`; a new choice must be listed (`VALIDATION_FAILED` on `timeZone`), null is the country's | toast |
| Workspace date format / time format | one of the 5 / 2, opening on the standard; equal to it sent as null | the enums, null is the standard | toast |
| Profile phone | optional; trimmed, ≤ 40; digits, spaces and `+ ( ) - .` only, a plus only first, six digits at least | `@Size(40)`; left out is unchanged, blank clears it; the same character rule (`VALIDATION_FAILED` on `phone`) | field |
| Profile LinkedIn | optional; trimmed, ≤ 255; a `linkedin.com/in/…` address, scheme optional | `@Size(255)`; left out is unchanged, blank clears it; a member profile on a LinkedIn host (`VALIDATION_FAILED` on `linkedinUrl`), stored as `https://www.linkedin.com/in/<slug>` | field |
| Profile photo | any picture the browser opens, framed square in the crop dialog and drawn as a ≤ 512px JPEG; one it cannot open is said in the dialog | ≤ the configured cap, 5 MB by default (`lightmove.avatars.max-upload-bytes`, named in the message), decoded as JPEG or PNG and re-encoded, anything else refused (`VALIDATION_FAILED` on `file`); 20 changes an hour per person, 300 per address | dialog banner |
| Email signature name | ≤ 60; blank is named for its layout | `@NotBlank @Size(60)` | field |
| Email signature fields | ≤ 160 name and company, 120 title, 40 phone and mobile, 255 LinkedIn and website, 200 address; blank follows the profile or workspace | the same `@Size`s; a website must be an http(s) address with a dotted host (`VALIDATION_FAILED` on `fields.website`), a LinkedIn a profile or company page (`fields.linkedinUrl`), a phone or mobile the profile's rule (`fields.phone`, `fields.mobile`) | field |
| Email signature default | "Use as my default" is fixed on while a signature is the default | exactly one while any exist: the first is it, `isDefault: false` on the default is ignored, deleting it hands the mark to the oldest left | — |
| Email signature body and disclaimer | ≤ 2,000 (Custom's signature, or Anything else under a fixed layout; counted under the editor and Save held past it) / ≤ 1,000 | `@Size(2000)` / `@Size(1000)` | field |
| Email signature pictures | Insert picture takes JPEG or PNG, each then a size and Square, Rounded or Circle; a seventh is refused before it uploads (toast) | ≤ 5 MB (`EMAIL_IMAGE_TOO_LARGE`), a JPEG or PNG under 40 megapixels (`EMAIL_IMAGE_UNREADABLE`); a save holds the words to six pictures, each the signer's own upload here, their photo or the workspace logo (`VALIDATION_FAILED` on `customBody`) | toast / field |
| Email signatures kept | New signature and Duplicate off at 10 | at most 10 per person per workspace (`EMAIL_SIGNATURE_LIMIT_REACHED`) | toast |
| Email template name | Save held while blank; ≤ 80 by `maxLength` | `@NotBlank @Size(80)` | field |
| Email template subject | optional; ≤ 200 by `maxLength`; a line break typed or pasted becomes a space | `@Size(200)`; one line (`VALIDATION_FAILED` on `subject`); blank stored as none | field |
| Email template body | Save held while blank, past 10,000, or while it holds a variable below | `@NotBlank @Size(10000)` | field |
| Email template variables | the line under the subject or the email names the first refused variable and Save waits | only the sequence's six and `bookingLink` (where booking pages are offered); `{{opener}}`, `{{signature}}`, an unknown variable and a fallback on `bookingLink` are `VALIDATION_FAILED` on `subject` or `body` | field |
| Email templates kept | New template and Duplicate off at 100 of one's own | at most 100 per person per workspace, by create or duplicate (`EMAIL_TEMPLATE_LIMIT_REACHED`) | toast |
| Email template edit | a colleague's shared one offers Duplicate alone | owner or `WORKSPACE_MANAGE` only (`EMAIL_TEMPLATE_NOT_YOURS`); another's personal one is missing (`EMAIL_TEMPLATE_NOT_FOUND`); a stale `version` is `EMAIL_TEMPLATE_STALE` | toast |
| Candidate tag label | trimmed, ≤ 40 | `@NotBlank @Size(40)` | toast |
| API key name | trimmed, ≤ 80 | `@NotBlank @Size(80)` | banner |
| API key scopes | at least one besides `mcp:use` (Create disabled); ticking a write ticks its read | known tokens only; at least one besides `mcp:use` (`API_KEY_READS_NOTHING`); a write brings its read; a workspace key is made with its own service account (V251) | banner |
| Webhook endpoint address | `https://` with a host (inline, Add disabled) | `@NotBlank @Size(2000)`; absolute `https` with a host, no credentials, no fragment; resolves to a public address on every send | inline under the field |
| Webhook endpoint events | at least one ticked (Add disabled) | `@NotEmpty @Size(10)`; each a known event type | banner |
| Assistant: confirm proposed changes (`POST /assistant/turns/{id}/changes`) | — (the panel's card waits for its mockup) | 1 to 20 `changes`, each an `index` of a change the stored turn holds (`VALIDATION_FAILED` on `changes`), `note` `@Size(500)`; the turn's own person only (`NOT_FOUND`); once per turn (`ASSISTANT_CHANGES_ALREADY_CONFIRMED`); each change then held to its capability's rules, answered per change | — |
| Public API: `Uncava-On-Behalf-Of` (a workspace key's writes) | — | a UUID naming an active staff member of the key's workspace, on a workspace key only (`API_KEY_ON_BEHALF_OF_INVALID`); checked after the scope and the workspace's switch | problem body |
| Changes through keys and AI apps (`PUT /workspace/external-writes`) | — (no screen yet) | both `publicApi` and `mcp`, `@NotNull` (`VALIDATION_FAILED`); `WORKSPACE_MANAGE` | — |
| Public API and MCP: add an executive (`POST …/candidates`, `uncava_add_candidate`) | — | `fullName` `@NotBlank @Size(200)`; `title` `@Size(200)`; `companyId` one of the position's companies (`NOT_FOUND`); `status` `@Size(40)`, a key of the pipeline, its first when omitted; `linkedinUrl` `@Size(500)`; `country`, `city` `@Size(100)`; then the Add form's own rules (`CANDIDATE_ALREADY_MAPPED`, suppression, a held profile); unknown fields refused | problem body; an MCP result's sentence |
| Public API and MCP: market search (`GET …/market/companies`, `uncava_search_market`) | — | `q` under two characters answers nothing; past the search's maximum length `VALIDATION_FAILED`; `limit` clamped to 1–25, 10 when omitted | problem body |
| Public API and MCP: add market companies (`POST …/companies`, `uncava_add_companies`) | — | `apolloAccountIds` 1 to 100, each `@NotBlank @Size(64)`, duplicates folded; `stage` `inUniverse`, `shortlisted` or `declined`; then Strategy's own rules (the bulk-add limit; already held, gone or off-limits skipped and counted) | problem body; an MCP result's sentence |
| Public API and MCP: plan a task (`POST …/candidates/{id}/tasks`, `uncava_create_task`) | — | `title` `@NotBlank @Size(200)`, one line; `kind` call, email, meeting, follow_up or todo; `assigneeUserId` `@NotNull`, on the position's team (`TASK_ASSIGNEE_NOT_ON_TEAM`); `dueAt` `@NotNull`; `detail` `@Size(500)`; unknown fields refused | problem body; an MCP result's sentence |
| Public API and MCP: task status (`PUT …/tasks/{id}/status`, `uncava_change_task_status`) | — | `status` done or open; the task held to the position in the route (`NOT_FOUND`); its own people or the team's manager (`TASK_NOT_YOURS`); a workspace key names a member (`API_KEY_ON_BEHALF_OF_REQUIRED`) | problem body |
| Public API: file a document (`POST …/candidates/{id}/documents`) | — | multipart `file`, the drawer's own rules (`lightmove.person-documents.*` size, the type sniffed from the bytes, not the name); `category` a `PersonDocumentCategory` token, guessed from the name when omitted | problem body |
| Public API and MCP: open a position (`POST /projects`, `uncava_create_position`) | — | `title` `@NotBlank @Size(160)`; exactly one of `clientId` (the workspace's) or `newClientName` (`@Size(160)`) (`VALIDATION_FAILED` on `clientId`); `type` search or mapping; `targetDate` `@PlausibleDate`; `PROJECT_CREATE`; a workspace key names a member (`API_KEY_ON_BEHALF_OF_REQUIRED`) | problem body |
| Public API and MCP: target date (`PUT /projects/{id}/target-date`) | — | `targetDate` `@PlausibleDate`, null clears; `PROJECT_EDIT` on the position | problem body |
| Public API and MCP: `Idempotency-Key` / `idempotency_key` | — | 1 to 255 printable ASCII characters (`IDEMPOTENCY_KEY_INVALID`); per credential for 24 hours; a different request under one key `IDEMPOTENCY_KEY_REUSED` (422); while the first runs `IDEMPOTENCY_IN_PROGRESS` (409) | problem body |
| Public API: executive status (`PUT …/candidates/{id}/status`) | — | `status` `@NotBlank @Size(40)`, a key of the workspace's pipeline; `reasonId` and `note` (`@Size(500)`) as the status pill asks them; unknown fields refused | problem body |
| Public API and MCP: stage of an executive or a company (`PUT …/stage`, `uncava_move_*_stage`) | — | `stage` `@NotNull`, `inUniverse`, `shortlisted` or `declined` (`VALIDATION_FAILED` on `stage`); unknown fields refused | problem body; an MCP result's sentence |
| Public API: remove an executive (`DELETE …/candidates/{id}`) | — | `If-Match` required (`PRECONDITION_REQUIRED`, 428), one strong ETag of the executive's current version (`PRECONDITION_FAILED`, 412) | problem body |
| Suppression list entry: LinkedIn profile, email (Settings → Data & retention) | at least one (Add to list disabled until then); the link names a member profile (`linkedin.com/in/…`, scheme optional), ≤ 500; email ≤ 320 | at least one (`VALIDATION_FAILED` on `linkedinUrl`); the link must name a member profile, a missing `https://` forgiven (`VALIDATION_FAILED` on `linkedinUrl`); email normalised, `@Email @Size(320)`; `@Size(500)` on the link; refused with no suppression keyset (`SUPPRESSION_UNAVAILABLE`) | field (banner for the keyset) |
| Suppression list entry: reason, note | reason Added by an admin (default) or Objected; note ≤ 500, counted | reason `manual` (default) or `objected`, never `erased` (`VALIDATION_FAILED` on `reason`); note trimmed, `@Size(500)` | field |
| Sub-processor objection: Why do you object? (Settings → Data & retention → Object to {provider}) | required, not blank; ≤ 2000, counted; Send objection held while blank and on a change already in effect | `@NotBlank @Size(2000)`, trimmed; `WORKSPACE_MANAGE`; the notice exists (`NOT_FOUND`) and has not taken effect, by UTC day (`SUBPROCESSOR_NOTICE_CLOSED`, 409) | the closed refusal turns the dialog to its closed state; anything else as a line in the dialog |
| Candidate privacy: firm's legal name, privacy contact email, notice link, default lawful basis (Settings → Data & retention, #923) | name ≤ 200; email shaped `a@b.c`, ≤ 320; link starts `https://` with a dotted host, ≤ 2048 (each under its field, before sending); basis one of three | `@Size(200)`; email normalised, `@Email @Size(320)`; link https with a host (`VALIDATION_FAILED` on `noticeUrl`), `@Size(2048)`; basis a `LawfulBasis` token; a blank field clears it; no notice is sent until name, email and link are all set (`CANDIDATE_PRIVACY_NOT_SET_UP`) | field (banner on a notice) |
| Candidate privacy: mode and consent purposes (Settings → Data & retention, #1267) | mode locked until the firm's details are saved; "Valid for" 12, 24 or 36 months; "Ask again" 0 to 90 days (under the field, before sending) | `privacyMode` a `CandidatePrivacyMode` token; consent before the firm's details are set refused (`CANDIDATE_PRIVACY_NOT_SET_UP`); `keepOnFileMonths` 12/24/36 and `renewalDaysBefore` 0–90 (`VALIDATION_FAILED` on the field); a field left out keeps what is held | field |
| Candidate retention period (Settings → Data & retention) | one of 12, 24, 36, 60 months or Never delete, from a select | one of 12, 24, 36, 60, or null for never (`VALIDATION_FAILED` on `months`); the column holds 12–120 by CHECK | toast |
| Due for deletion: page, people to keep or delete (Settings → Data & retention) | the list draws 200 at a time; Delete sends the ticked people 25 to a request | `limit` 1–500, `offset` ≥ 0 (`VALIDATION_FAILED` on `limit` / `offset`); at least one person, ≤ 200 to keep and ≤ 50 to delete (`VALIDATION_FAILED` on `personIds`) | toast |
| Delete workspace: name typed back (Settings → General) | Delete workspace wakes only on the name, case and outer spaces forgiven | `confirmName` equals the name, case-insensitively, trimmed (`WORKSPACE_NAME_MISMATCH`) | banner |
| Delete my account: proof (Settings → Profile) | a password account: Delete my account wakes once the password is typed (and the code, where two-factor is on); an account with none: once the preview says it signed in within 10 minutes, its provider's popup offered until then; the only admin of a workspace or only lead of a live position is shown what to hand over instead | a password account: the password (`VALIDATION_FAILED` on `currentPassword` when blank; `CURRENT_PASSWORD_INVALID` on `currentPassword`), and with two-factor on the app's code or a recovery code (`MFA_CODE_INVALID` on `code`); an account with none: a sign-in within `lightmove.auth.mfa.recent-sign-in` (`ACCOUNT_SIGN_IN_AGAIN`); refused while it is the only admin of a workspace or the only lead of a live position (`ACCOUNT_HANDOVER_REQUIRED`, naming them); `@Size(1024)` password, `@Size(32)` code | field (banner for `ACCOUNT_SIGN_IN_AGAIN`; the hand-over view for `ACCOUNT_HANDOVER_REQUIRED`) |
| AI on people: Infer gender, Infer nationality, Draft assessments with AI, AI-enrich on capture (Settings → Data & retention) | four switches, each saved as it is flipped; turning gender or nationality off asks first, saying how many candidates it clears | all four required booleans (`VALIDATION_FAILED` on the missing one); `WORKSPACE_MANAGE` (403) | toast |
| Export workspace data (Settings → Data & retention) | Start export disabled while one is building | one build at a time per workspace (`WORKSPACE_EXPORT_RUNNING`); a download only of a ready one before it expires (`WORKSPACE_EXPORT_UNAVAILABLE`) | toast |
| Two-factor: current password | required where the account has a password; not drawn for one that has none | required where the account has one (`VALIDATION_FAILED` on `currentPassword` when blank); must match (`CURRENT_PASSWORD_INVALID` on `currentPassword`); an account with none turns it on only within `lightmove.auth.mfa.recent-sign-in` (10 min) of signing in (`MFA_SIGN_IN_AGAIN`), and off or new codes with the code alone | field (banner for `MFA_SIGN_IN_AGAIN`) |
| Two-factor: code to turn on | six digits, spaces dropped | `@NotBlank @Size(32)`; the app's code for the new secret (`MFA_CODE_INVALID` on `code`) | field |
| Two-factor: code to turn off or get new recovery codes | six digits or a recovery code | `@NotBlank @Size(32)`; the app's code or an unused recovery code (`MFA_CODE_INVALID` on `code`) | field |
| Audit log dates (Settings → Security) | the end picker starts at the start date and the start picker ends at the end date | `from` before `to`, `to` exclusive (`VALIDATION_FAILED`); an unknown category or outcome is `VALIDATION_FAILED` | inline line in place of the table |
| Audit log export | — | past `lightmove.export.max-audit-events` (10,000) the whole export is refused (`VALIDATION_FAILED`), never cut short | toast |
| Task preset name | trimmed, ≤ 80, one line | `@NotBlank @Size(80)`, no line break | toast |
| Pipeline automation status | live statuses in process only; the switch turns on only with one chosen | `@NotNull enabled`; on needs a `statusId` (`VALIDATION_FAILED` on `statusId`); the status the workspace's (404), in process (`VALIDATION_FAILED`) and live (`PIPELINE_STATUS_RETIRED`) when switched on, so a paused rule still switches off | toast |
| Pipeline stage or status name (Settings → Pipeline) | trimmed, ≤ 40 | `@NotBlank @Size(40)`; a stage's name is unique in the workspace, a status's within its stage only (V226: Withdrew may be a way out at several stages), case ignored, on add, rename and a move to another stage (`PIPELINE_LABEL_TAKEN`); a retired status of that name in the stage is `PIPELINE_STATUS_RETIRED` on add | toast |
| Reason for leaving the process: name and statuses (Settings → Pipeline) | trimmed, ≤ 60; ticks only live statuses out of process | `@NotBlank @Size(60)`; unique in the workspace, case ignored (`EXIT_REASON_TAKEN`; a retired one of that name is `EXIT_REASON_RETIRED` on add); every `statusIds` entry the workspace's and out of process, a retired one only if already linked (`VALIDATION_FAILED` on `statusIds`); a reorder names every live reason once (`PIPELINE_ORDER_INVALID`) | toast |
| Why someone left: way out, reason and note (one dialog for every move out of process: a status picker, a drop on the board's Out of process band, the drawer's Reason pill, the positions list's Why line, the Add executive form saved at a way out; the extension's capture and record offer statuses in process only) | Way out filled in from a picker and changeable, chosen in the dialog after a drop, stated as text where the stage has one; Done wakes once a way out is set and, where that way out offers reasons, a reason is picked; a way out offering none saves with none; a reason that asks for a note (Other) wakes only with a non-blank note; 500 characters, counted; changing a reason in place always needs one | a move to a way out that offers reasons names one (`EXIT_REASON_REQUIRED`) — so does an add or a whole-record save at one (`exitReasonId`/`exitNote`), offered at that status (`EXIT_REASON_NOT_OFFERED`; a retired one `EXIT_REASON_RETIRED`), with a note where it asks for one (`EXIT_REASON_NOTE_REQUIRED`); note `@Size(500)`, trimmed; a status in process, or a way out offering none, takes none (`EXIT_REASON_NOT_OFFERED`); a change in place keeps the reason held even once retired | toast |
| A status's ⋯ → Mark out of process | disabled on its stage's default; asks first when anyone holds it or an automation points at it | never on a stage's default, nor a flagged status made default (`PIPELINE_DEFAULT_IN_PROCESS`) | toast |
| Retiring a stage or status | asks first when an automation points at it; while anyone holds a status it reaches, the dialog counts them and offers no Retire | a stage with live statuses needs `retireStatuses` (`PIPELINE_STAGE_NOT_EMPTY`); never the last live stage (`PIPELINE_STAGE_REQUIRED`), nor the last live status in process (`PIPELINE_STATUS_REQUIRED`); never a status anyone holds, alone or with its stage (`PIPELINE_STATUS_HELD`) | toast |
| Working hours (Meetings & email, Availability) | each day on or off, start and end from the half-hour picker (end may be 23:59), end after start, at least one day | each day once, on the half hour or ending 23:59, end after start, ≥ 1 day (`VALIDATION_FAILED` on `weeklyHours`) | inline + toast |
| Recently approached window | whole number, 0 to 365 days | 0..365 (`VALIDATION_FAILED` on `days`) | inline + toast |
| Daily email limit | whole number, 1 to the deployment's ceiling (workspace) or the workspace's (a consultant's) | 1..`max-daily-cap` for the workspace, 1..the workspace's for a consultant (`VALIDATION_FAILED` on `dailyEmailCap`) | inline + toast |
| Own app client ID (Settings → Integrations) | 1–255, `[A-Za-z0-9._-]`; Google ends in `.apps.googleusercontent.com`, Microsoft a GUID | the same (`@Size(255) @Pattern`, then `WorkspaceIntegrationService`) | field |
| Own app tenant (Microsoft) | required; a GUID or a domain with a dot — never `common`, `organizations` or `consumers` | the same | field |
| Own app secret | required in the set-up form and in Replace (the screen never sends a blank one); ≤ 2048; never trimmed, but any space, tab, line break, control or invisible format character (a zero-width space, a BOM) refused; for Microsoft a GUID (the Secret ID) refused | blank keeps the one held for the same client ID (an API caller's path; the screen no longer takes it); the rest the same, after `@Size(2048)` | field |
| Own app secret expiry | Microsoft only, and required with every new secret; from the browser's today to 24 months out | a date sent for Google or Zoom refused; Microsoft's optional, held to UTC today..+24 months with a day's slack either side (the browser's day may differ), unless the same app keeps its secret and its date | field |
| Own app keys, Save and verify / Verify again | — (the provider decides) | the provider's token endpoint is asked first, outside any transaction: a refusal is `INTEGRATION_KEYS_REFUSED` with the provider's code as `providerError`, no answer (or an Entra refusal not about the keys) `INTEGRATION_PROVIDER_UNREACHABLE`, past ten checks a minute per workspace on an instance `RATE_LIMITED`; none of them writes anything. Verify again keeps the answer either way | banner ("{Provider} refused these keys ({code}). Nothing was saved." / "… The saved secret is unchanged.") / toast |
| ☐ Invitation role | always sent | not required (MEMBER when absent) | — |

### Platform console

Staff only (`docs/platform-console.md`). A caller holding no platform action is answered 404 before any of these rules is reached.

| Field | Client | Server | Shown as |
|---|---|---|---|
| Platform: Confirm it's you (the code before a high-impact platform action) | six digits or a recovery code (`secondFactorCodeRule`) | `@NotBlank @Size(32)`; the app's code or an unused recovery code (`MFA_CODE_INVALID` on `code`); no enabled factor is `MFA_NOT_ENABLED`; 10 an hour per account | field |
| Platform prompt: Instructions | required; for a prompt with variables, each of them kept as written | `@NotBlank @Size(40000)`; a prompt shipped with `{variables}` keeps exactly those, in a text that still fills in (`PROMPT_CONTRACT_BROKEN` on `body`, naming the prompt's own variables only) | field |
| Platform prompt: Model | one of the listed models, or Default model; a model the prompt cannot use is disabled with its reason | on the catalogue, not past its retirement date, and able to do what the prompt needs (`PROMPT_MODEL_UNAVAILABLE` on `modelId`); `provider` and `modelId` together or neither | field |
| Platform prompt: Temperature, Thinking budget, Max output tokens | a number inside the range of the model that would answer (the chosen one, else the configured one; none held when neither is listed); a decimal takes a point and a comma is refused, never read; the two token counts are whole numbers; empty is the default | inside the range `AiModelCatalog` declares for the chosen model, or for the configured one under Default model (`VALIDATION_FAILED` on `settings.temperature`, `settings.thinkingBudget`, `settings.maxOutputTokens`); a setting under Default model when the configured model is not on the catalogue is `PROMPT_MODEL_UNAVAILABLE` on `modelId`; unset keeps the feature's default | field |
| Platform prompt: Change note | required, ≤ 300; Save as new version held while empty | `@NotBlank @Size(300)` | field |
| Platform prompt: Why put it live anyway / Why roll back | asked for a rollback, and for a version whose check in the dialog is not No worse (a regressed run, or no finished run on the holdout cases); not drawn after a passing run; where asked, required, ≤ 500, the confirm button held while empty | `@Size(500)`; required for a rollback and for any version whose latest holdout run against the one serving did not find it no worse, or that has none (`VALIDATION_FAILED` on `reason`); the version must exist (`NOT_FOUND`) and not already serve (`PROMPT_ALREADY_LIVE`); its model, where it names one, must still be usable today (`PROMPT_MODEL_UNAVAILABLE`, banner); a fresh two-factor code (`PLATFORM_STEP_UP_REQUIRED`) | field |
| Platform variable: New value | a whole number inside the variable's own range ("Enter a whole number from 1 to 25."); Save is not held | the same range, read from `ApplicationVariable` (`VALIDATION_FAILED` on `value`); a value it already has is refused on `value` too; a key off the list is `404`; a fresh two-factor code (`PLATFORM_STEP_UP_REQUIRED`) | field |
| Platform variable: Change note (on a change and on Reset to default) | required, ≤ 500; Reset to default held while empty | `@NotBlank @Size(500)`; a reset of a variable nothing overrides is `PLATFORM_SETTING_NOT_CHANGED` | field; banner for the reset refusal |
| Platform sub-processors: Provider, Region, What it receives, Purpose (Publish a sub-processor change) | required, trimmed; ≤ 120, ≤ 80, ≤ 200, ≤ 200; Publish held while any field is empty | `@NotBlank` and `@Size(120 / 80 / 200 / 200)` on `provider`, `region`, `receives`, `purpose`; a fresh two-factor code (`PLATFORM_STEP_UP_REQUIRED`) | field |
| Platform sub-processors: Takes effect | required; the picker starts at today (UTC) + 30; an earlier day is refused on Publish: "Takes effect must be at least 30 days from today." | `@NotNull`; on or after today (UTC) + 30 (`VALIDATION_FAILED` on `effectiveOn`, the same sentence); a CHECK holds it to `published_at`'s day + 30 | field |
| Platform sub-processors: Link to the published list | required, ≤ 500; `https://` and no spaces, else "Enter a link that starts with https://" on Publish | `@NotBlank @Size(500)`; `https://` with a host and no spaces (`VALIDATION_FAILED` on `listUrl`, the same sentence); a CHECK holds the prefix | field |
| Platform evals: Import cases (the file) | a `.jsonl` file is read before anything is added; Add N cases is held while a row is at fault or the file adds nothing | one case per line, each with `key` (letters, digits, `.`, `-`, `_`; ≤ 40; never one the dataset has held), `name` (≤ 200), `split` `DEV` or `HOLDOUT`, `source` `SYNTHETIC` and an `input` (and `expected`) its prompt's subject accepts; a prompt with no subject takes none (`EVAL_SUBJECT_UNAVAILABLE`); a commit of a file with a row at fault adds nothing (`EVAL_IMPORT_INVALID`) | every row at fault listed by its line in the dialog; other refusals as a banner there |
| Platform evals: Start a run (Prompt, Candidate, Against, Dataset, Cases) | only prompts whose cases can be run; Candidate is any version but the live one, Against opens on the live one; the two must differ; Start run is held until the estimate arrives, and while it names no case or more calls than one run may make | the dataset exists (`NOT_FOUND`) and its prompt can be run (`EVAL_SUBJECT_UNAVAILABLE`); both versions exist and differ (`VALIDATION_FAILED` on `candidateVersion` / `baselineVersion`) on models still usable (`PROMPT_MODEL_UNAVAILABLE` on the same); the split holds a case in use (`EVAL_NO_CASES`); cases × 2 × repeats within `lightmove.platform.eval.max-calls-per-run` (`EVAL_RUN_TOO_LARGE`); no other run queued or going (`EVAL_RUN_IN_PROGRESS`) | a version's refusal under its field; the rest as a banner in the dialog |
| Platform evals: Label pairs (a pick on each criterion) | Save and next is held until every criterion of the pair has a pick; the picks made so far are shown again on return | the pair exists (`NOT_FOUND`); exactly one pick, `A`, `B` or `TIE`, for every criterion of its rubric (`VALIDATION_FAILED` on `picks`); starting needs 20 pairs from finished runs on the dev cases (`EVAL_CALIBRATION_NO_PAIRS`) | toast |
| Platform evals: Check the judge | offered only once every pair is labelled, and not while a check goes | every pair labelled on every criterion (`EVAL_CALIBRATION_INCOMPLETE`); no check of that rubric queued or going (`EVAL_JUDGE_CHECK_IN_PROGRESS`) | toast |

### Position templates

One editor (`TemplateEditorPage`) for a firm's own templates (Settings → Templates, `scope="workspace"`) and the
platform library (Platform → Templates, `scope="library"`, staff only). The server's rules are
`PositionTemplateValidator`'s, which the import runs too; they mirror the brief's own limits, so a template never
seeds a brief its own write would refuse. Save is held while the draft is unchanged or a rule listed under the form
fails; a server refusal names every field at fault in the banner above the form.

| Field | Client | Server | Shown as |
|---|---|---|---|
| Template title | required (Save held, "Give the template a title."); ≤ 160 by `maxLength` | trimmed, `@NotBlank @Size(160)` | banner |
| Discipline, seniority | selects, always one chosen | `@NotNull` | banner |
| Summary | ≤ 300 by `maxLength` | trimmed, blank stored as none, `@Size(300)` | banner |
| Match keywords | chips: ≤ 20, each ≤ 80, lower-cased as typed | trimmed, lower-cased, blanks and repeats dropped; ≤ 20, each ≤ 80 on `keywords` | banner |
| Department | ≤ 160 by `maxLength` | `@Size(160)` on `body.department` | banner |
| Key responsibilities | chips: ≤ 20, each ≤ 200 | ≤ 20, each ≤ 200 | banner |
| Ideal profile | ≤ 4,000 by `maxLength` | ≤ 4,000 on `body.narrative` | banner |
| Strategic priorities | chips: ≤ 20, each ≤ 120 | ≤ 20, each ≤ 120; two sharing a name, case and outer spaces ignored, refused | banner |
| Reports to | ≤ 160 by `maxLength` | ≤ 160 on `body.reportsTo` | banner |
| Notice period | a picker of the brief's five periods; a pair recorded outside them stays offered, "(as recorded)" | `body.noticeValue` 0–999 | banner |
| Direct reports | chips: ≤ 30, each ≤ 160 | ≤ 30, each ≤ 160 | banner |
| Currency | `CurrencySelect` over the served list; a new template opens on the workspace's currency | three capital letters and an ISO 4217 code (`body.currency`) | banner |
| Target bonus and basis | a number, two decimals by `step`; basis optional | ≥ 0, ≤ 999,999,999,999.99, two decimals; inside the basis's own ceiling (`BonusBasis.admits`, the brief's rule) on `body.bonusValue` | banner |
| Incentive vesting | ≤ 200 by `maxLength` | ≤ 200 on `body.incentiveVesting` | banner |
| Benefits | ≤ 20 rows (Add hidden at 20), name ≤ 120; a blank name holds Save ("Name every benefit.") | ≤ 20; every one named, ≤ 120 | banner |
| Screening criteria | ≤ 30 rows (the add row hidden at 30), text ≤ 300; a blank one holds Save ("Every criterion needs its text.") | ≤ 30; every one with text, ≤ 300 | banner |
| Competencies (each panel) | ≤ 10 rows a panel; name ≤ 120, description ≤ 300; a blank name holds Save; weights 0–100 each, and a panel with rows must total 100 (Save held) | ≤ 10 a panel; every one named and given a panel, name ≤ 120, description ≤ 300, weight 0–100, and a panel with rows totals 100 (`body.competencies.technical` / `.behavioural`) | banner |
| Save over someone else's save | sends the version it opened | `TEMPLATE_STALE` (409) unless the version matches | banner with Reload |
| Archive (library) or hide (a firm's view of a library template) | the fallback template offers neither; a firm's own copy of a library template offers Reset, not Hide | the fallback is never archived or hidden (`TEMPLATE_FALLBACK_REQUIRED`); hiding a library template the firm has its own copy of is `CONFLICT` ("Reset your firm's copy of this template before hiding it") | toast |
| Import templates (the file) | the file is read and checked before anything is written; Import is held while a row is at fault or nothing would be written | each row against the rules above; a commit with any row at fault writes none (`TEMPLATE_IMPORT_INVALID`) | every row at fault listed in the dialog; other refusals as a banner there |

### Projects and clients
| Field | Client | Server | Shown as |
|---|---|---|---|
| Position title | trimmed, ≤ 160 | `@NotBlank @Size(160)` | field |
| New position: business unit / client | required; a new one ≤ 160; a database company already on the books is offered as that record, by company even when renamed | `clientId` or `newClient`, exactly one (`VALIDATION_FAILED` on `clientId`); a new one is made in the position's own write, so a refused position keeps none; a name or universe company already held is `CLIENT_ALREADY_EXISTS` with `clientId`, which the modal files under, an archived holder `CLIENT_NAME_ARCHIVED` / `CLIENT_COMPANY_ARCHIVED`; `newClient.customName` `@Size(160)` | field (length, none chosen), banner (archived) |
| New client: company from the database | a company already on the books — by company even when renamed, or by name — wears the CLIENT badge and is refused | the same holders as above: `CLIENT_ALREADY_EXISTS` (`clientId`), `CLIENT_NAME_ARCHIVED`, `CLIENT_COMPANY_ARCHIVED` | toast |
| Archive business unit / client: name typed back | as the position's; off while any of its positions is live, which it lists | `@NotBlank @Size(200)`; `ConfirmationName`; `CLIENT_HAS_LIVE_POSITIONS` (409, `positionIds`) | banner |
| Archive position: title typed back | Archive stays off until it matches — case, spacing and dashes forgiven (`confirmationNameMatches`) | `@NotBlank @Size(200)`; `ConfirmationName`, same rule → `ARCHIVE_NAME_MISMATCH` (400) | banner |
| Delivery / mapping target date | ordered | `ProjectTimeline` | field |
| Start / delivery / mapping / target date | ordered | 2000–2100 (`@PlausibleDate`) | field |
| ☐ Client contact position | required | optional | banner |
| ☐ Client contact invite, resend, cancel | name, title and work email | work email; the hourly invitation budget (`RATE_LIMITED`), whichever path it takes; resend and cancel only while the contact is invited (`NOT_FOUND`, and the row re-reads); a refused resend email `INVITATION_EMAIL_NOT_SENT` | banner / toast |
| ☐ Client name, sector, country, domain | no `maxLength`, no domain check | 160/96/64/160 | toast |
| ☐ Off-limits note | — | unbounded | toast |
| Business unit / client notes | the note editor's Markdown, ≤ 4000 held under the box (both drawers' Save waits on it); sent only when changed, so stored plain notes stay plain | `@Size(4000)`; `notesFormat` an `ApiValueEnum`, plain when absent | toast |
| Dashboard name (new, rename) | trimmed, required, ≤ 80 (zod) | `@NotBlank @Size(80)` | field (client), toast (server) |
| Start page (Settings → Profile) | one of the offered pages; a dashboard or a position is required once that option is chosen ("Choose a dashboard" / "Choose a position"); a pure client is offered Home, Positions and a position, Outreach left off | `kind` one of `HOME`, `POSITIONS`, `CANDIDATES`, `TASKS`, `DASHBOARD`, `POSITION`; `dashboardId` for `DASHBOARD`, `projectId` and `section` (`BRIEF`, `STRATEGY`, `UNIVERSE`, `OUTREACH`, `DASHBOARD`) for `POSITION` (else `VALIDATION_FAILED`); a page the member may not open — a dashboard not theirs or not shared, a position without `WORK_VIEW` (`WORK_EXECUTE` for Outreach), a staff page for a pure client, anything of another workspace — is one `START_PAGE_UNAVAILABLE` | field (client and `START_PAGE_UNAVAILABLE`), toast (other) |
| Dashboard charts | at most 30; only the chart types the query's answer fits can be picked; options from the query's own choices | ≤ 30 (`DASHBOARD_TOO_MANY_WIDGETS`); the query exists on this kind of dashboard (`CHART_QUERY_NOT_FOUND`, a retired one kept only if already saved); `CHART_TYPE_NOT_ALLOWED`; `CHART_OPTION_INVALID`; a `layout` on the twelve-column grid (`0 ≤ x`, `x + w ≤ 12`, `1 ≤ h ≤ 24`, else `VALIDATION_FAILED`); stale `version` → `DASHBOARD_STALE` | toast |
| Chart title | ≤ 80, optional (blank uses the query's name) | `@Size(80)` | toast |

### Position brief
Limits mirrored in `features/position/lib/briefLimits.ts`. A blank role title, benefit, criterion or competency name
is held back rather than sent (the step does not save until it is named) and the field says so.

| Field | Client | Server | Shown as |
|---|---|---|---|
| Role title | ≤ 160; blank held, "Nothing on this step saves until it has one" | `@NotBlank @Size(160)` | field |
| Department, city, ideal profile | ≤ 160 / 120 / 4000 | same | toast + rail |
| Responsibilities | ≤ 20 × 200, no duplicates | ≤ 20 × 200 | toast + rail |
| Org chart seats | ≤ 60, no cycles; title / name ≤ 160 | 1–60, `OrgChartRules`, 160 | sentence |
| Notice period | five options | 0–999 | toast + rail |
| Target start | date picker | 2000–2100 (`@PlausibleDate`) | toast |
| Salary, incentive | ≤ 15 digits | ≥ 0 | toast + rail |
| Bonus | % or months: two decimals, ≤ 100 % / 24 months; fixed: ≤ 15 digits; a basis change clears a figure the new basis cannot read (money ↔ share, or past its ceiling) | same, by `BonusBasis.admits` (a template's too) | toast + rail |
| Currency | picker | ISO 4217 (`@CurrencyCode`) | toast + rail |
| Benefits | ≤ 20 × 120, blank held | ≤ 20 × 120, `@NotBlank` | toast + rail |
| Competency name / description | ≤ 120 / 300, blank name held | same | toast + rail |
| Competency weight, technical share | 0–100 | 0–100, DB CHECK | — |
| Criteria | ≤ 30 × 300, no duplicates, blank held | ≤ 30 × 300 | toast + rail |
| `reading` on a step's write (#1452, never typed) | sent only by a document fill: the version, the scalars and row counts the fill left as the document's | `version` `@Positive` or null; ≤ 12 `fields` × 64; ≤ 6 `listItems` × 64, each 1–60; keys outside the step ignored; a version counts only once it has served | — |
| Document | `accept`; ≤ 10 MB before upload | ≤ 10 MB; name **and bytes** must agree on PDF / DOC / DOCX / TXT — the declared type decides nothing | sentence |

### Strategy
| Field | Client | Server | Shown as |
|---|---|---|---|
| Range min / max | digits only, ≤ 15; min > max is flagged under the inputs and saved as no range, so the rest of the filter still saves | `@AssertTrue` min ≤ max | sentence |
| Saved search name | trimmed, ≤ 120 | `@NotBlank @Size(120)`, unique | sentence |
| People name (the toolbar's search box, not the rail) | ≤ 120 | `@Size(120)` | toast + autosave |
| ☐ People chips | ≤ 50 items, no item length | ≤ 50 × 160/500 | toast |
| ☐ People: file selected | everyone loaded | 1–25 | toast |

### Companies, executives, candidates
| Field | Client | Server | Shown as |
|---|---|---|---|
| Company name, industry, country, city | ≤ 200/200/100/100 | same | banner |
| ☐ Custom field values | no length | TEXT unbounded, DATE unchecked, NUMBER accepts NaN | toast |
| ☐ Custom column label | no `maxLength` | ≤ 60 | toast |
| Executive name | trimmed, ≤ 200 | `@NotBlank @Size(200)` | banner |
| Add executive: LinkedIn profile lookup | asked on paste, blur, Enter or Look up only for a `linkedin.com/in/…` address (scheme optional), once per address; a web address otherwise, as the field always was | `@NotBlank @Size(500)`; a member profile on a LinkedIn host, a missing `https://` forgiven (`PROFILE_LOOKUP_NOT_A_PROFILE`); `WORK_EXECUTE`; a suppressed profile (`PERSON_SUPPRESSED`) or a known person whose processing is restricted (`PERSON_PROCESSING_RESTRICTED`) refused before any vendor read; rate-limited per user, `lightmove.enrichment.profile-lookups-per-user-per-minute` (20, `RATE_LIMITED`); a provider that fails (`PROFILE_LOOKUP_FAILED`); a profile the position maps answers `held`, no provider `unavailable`, nothing found `notFound` | the line under the field |
| Add executive: Note (also the plugin's and a sheet's Note column) | trimmed, ≤ 10000 (the server's note limit) | `SaveCandidateRequest.note` `@Size(10000)`, trimmed; blank files nothing; filed once as a plain general note about the position, the same words already there skipped; a sheet's cell clipped to 4000 | field |
| Restrict processing: reason | Restrict wakes only with a non-blank reason; 500 characters, counted | `@Size(500)`; required when restricting (`VALIDATION_FAILED` on `reason`); a restricted person is refused at every use (`PERSON_PROCESSING_RESTRICTED`) | banner; the refusal as a toast where it is met |
| Mark as notified: the day told (#923) | today or earlier; Mark as notified waits for a day | a `YYYY-MM-DD` day no later than tomorrow UTC (`VALIDATION_FAILED` on `notifiedOn`) | banner |
| Send privacy notice (one, or a selection) | — | refused until the firm's details are set (`CANDIDATE_PRIVACY_NOT_SET_UP`), with no email on file (`PRIVACY_NOTICE_NO_EMAIL`), do not contact, restricted, suppressed, or told in the last 14 days (`PRIVACY_NOTICE_RECENTLY_SENT`), or past the workspace's daily cap (`PRIVACY_NOTICE_DAILY_LIMIT`); a selection skips each and answers who and why; ≤ 500 people | banner (one); the skipped list (a selection) |
| Stop emails (public, #924: the privacy page's button and a mail app's one-click Unsubscribe) | — | no body read; a link past its date refused (`PRIVACY_LINK_EXPIRED`); rate-limited per link 10/hour and per IP 1,000/hour (`RATE_LIMITED`); a second use answers 200 and records nothing | banner on the page |
| Ask for consent (one, or a selection, #1267) | at least one purpose ticked; a purpose already given past the renewal window, or asked, declined or withdrawn in the last 14 days, can't be ticked | refused outside consent mode (`CONSENT_REQUESTS_OFF`) or before the firm's details are set (`CANDIDATE_PRIVACY_NOT_SET_UP`); `purposes` must be offered by the firm; `share_with_client` only for one person, with `projectId` a position they are on (`VALIDATION_FAILED` on the field) and the caller works (`WORK_EXECUTE`, else `FORBIDDEN`; the dialog lists only those), never in a selection; no email, do not contact, restricted or suppressed as a notice; everything already agreed (`CONSENT_ALREADY_GIVEN`) or asked, declined or withdrawn in the last 14 days (`CONSENT_RECENTLY_REQUESTED`); past the daily cap shared with notices (`PRIVACY_NOTICE_DAILY_LIMIT`); a selection skips each and answers who and why; ≤ 500 people | banner (one); the skipped list (a selection) |
| Ask to share with client (#1267 phase 3) | Name the client disabled on a confidential position; Send disabled while already agreed, or asked, declined or withdrawn in the last 14 days | `WORK_EXECUTE`; refused outside consent mode or with share not offered (`CONSENT_REQUESTS_OFF`); naming the client of a confidential position (`SHARE_CLIENT_CONFIDENTIAL`); already agreed (`CONSENT_ALREADY_GIVEN`), asked, declined or withdrawn in the last 14 days (`CONSENT_RECENTLY_REQUESTED`), the daily cap and unreachable people as Ask for consent | banner |
| Consent register download (#1267 phase 3) | — | `CANDIDATE_POOL_MANAGE` (workspace) or `WORK_EXECUTE` (position); refused past the export cap (`VALIDATION_FAILED`) | toast |
| Record an answer (#1267) | day today or earlier | `purpose` a `ConsentPurpose` token; a share needs `projectId`, a position they are on and the caller works (`WORK_EXECUTE`); `answer` given, declined or withdrawn; `answeredOn` not in the future (`VALIDATION_FAILED` on the field) | banner |
| Consent answers (public, #1267) | Send disabled until one purpose is answered | ≤ 10 answers; a consent request link takes `given` or `declined` while it is open, a manage link `withdrawn` (`VALIDATION_FAILED` on `answer`); a consent the link did not ask about, or a notice or stop link, `NOT_FOUND`; a link past its date refused (`PRIVACY_LINK_EXPIRED`); rate-limited per IP and link (`RATE_LIMITED`); an answer already given changes nothing | banner on the page |
| Privacy page request (public, #923) | — | `copy` or `deletion` (`kind`; `objection` is refused here, it has its own route); a link past its date refused (`PRIVACY_LINK_EXPIRED`); rate-limited per IP and link (`RATE_LIMITED`) | banner on the page |
| Do not contact, Candidates drawer (`PUT /candidates/{id}/do-not-contact`, #1489) | the pill; with data protection on, marking asks first ("Mark {name} do not contact?") and sends no reason | `reason` `@Size(500)`, trimmed, blank kept as none; **with data protection on a mark ignores `reason`** (not refused): it records the person's objection with the fixed reason "Objected when contacted, recorded by the team"; a keyset the deployment cannot read refuses the mark (`SUPPRESSION_UNAVAILABLE`); clearing is refused while an `objected` suppression entry holds their profile or an address (`PERSON_OBJECTION_HELD`, 409), an entry for another reason holds nothing | banner in the dialog (mark); toast (clear) |
| Delete person permanently: full name typed back | the button wakes only on a match (case, spacing and dashes forgiven, `confirmationNameMatches`) | `@NotBlank @Size(200)`; `ConfirmationName.matches` the person's name (`VALIDATION_FAILED` on `confirmName`); refused while an email to them is sending (`PERSON_ERASE_SEND_IN_FLIGHT`) | banner (an alert for the email) |
| Executive LinkedIn profile and emails, on every door | — | not on the workspace's suppression list (`PERSON_SUPPRESSED`): the add form, the plugin and a spreadsheet row are refused, and so is mapping someone the workspace already knows whose own profile or address is listed; an edit only for a profile or address it adds; Find executives, People Search and the Candidates page's Add to position leave the person out unfiled; a workspace holding entries the keyset cannot read is refused at every door (`SUPPRESSION_UNAVAILABLE`) | banner (row error on import; toast on Add to position) |
| Executive currency | picker over the served list; a stored code stays offered | ISO 4217, blank and case forgiven (`@SuppliedCurrencyCode`) | banner |
| ☐ Languages | one string ≤ 1200; a profile holding more than 20 reopens, and replays, its first 20 | ≤ 20 × 60; research is held to the same, so every section's save can replay it | banner |
| Executive career history | ≤ 25 posts; a profile holding more replays its 25 most recent on any section's save; a post's company and title ≤ 200, period ≤ 60, refused on that post's row | `@Size(25)`, each post's company and title ≤ 200, period ≤ 60; research keeps its 25 most recent | the post's row (banner for the list) |
| Executive package figures, years of experience; company employees and revenue | whole numbers only ("… must be a whole number"); a bonus as a share of base may carry decimals, and comes to a rounded amount | `Long` / `Integer` | field |
| Executive expected base, expected total package (Compensation, V249) | whole numbers, 0 or more ("… must be a whole number", "… must be 0 or greater"), in the section's one currency; blank is not established | `compensation.expectations.*`: `@PositiveOrZero` `Long`, no upper bound; null is not established, never nought | field (banner for the server's) |
| Executive expectations, in their words | one line, trimmed, ≤ 200 (`maxLength`) | `@Size(200)`, blank stored as none; V249's CHECK | banner |
| Executive available from | free text, trimmed, ≤ 60 (`maxLength`): "Jan 2027", "Immediately" | `@Size(60)`, blank stored as none; V249's CHECK | banner |
| Executive mobility | a select: Not established (the blank) · Not open to relocating · Open within the country · Open within the region · Open internationally | a `Mobility` token (`none`, `country`, `region`, `international`), blank or omitted is not established (`ApiValueEnum`): 400 "That is not a valid mobility"; V249's CHECK | banner |
| Executive mobility note ("Where, or what would make a move work") | one line, trimmed, ≤ 200 (`maxLength`) | `@Size(200)`, blank stored as none; V249's CHECK | banner |
| Executive LinkedIn URL; company website and LinkedIn | refused on the field where the server would drop it: whitespace, a character `java.net.URI` refuses, or a host that is not letters, digits, dots and inner hyphens (`toBrowsableUrl`) | `SuppliedText.browsableUrlOrNull`: kept only when `URI` parses it with an http(s) scheme and a host, else stored as none | field |
| Executive contacts per channel | ≤ 10 addresses and ≤ 10 numbers | a write that grows a channel past 10 is refused (`CONTACT_LIMIT_REACHED`); one already past it saves; a contact lookup fills a channel up to 10 and no further | banner |
| Executive status on a profile save | not sent: a section's save replays no status, which has its own write | a status equal to the one held is no move and is never re-checked, so a retired status they still hold refuses nothing; another one must be offerable (`PIPELINE_STATUS_RETIRED`) | banner |
| ☐ Phone | none | a digit | banner |
| Phone Save as (#1337) | offered only for a number given a calling code from the person's or the firm's country | `WORK_EXECUTE`; `@NotBlank @Size(320)` `number`; a number with no calling code to add, or no longer held, `VALIDATION_FAILED`; the code is read on the server, never sent | toast |
| Contact primary (per channel) | one star per channel; moving it clears the others | at most one `primary` per channel (`VALIDATION_FAILED` "Only one email can be primary"); none listed leaves the first of the ledger's order standing in | toast |
| ☐ Candidates search `q`, `page` | none | unbounded `q`; `page × size` overflows | — |
| ☐ Companies search box `search` (triage list, its people read, talent map, export; the Pipeline's `q`) | trimmed | trimmed, case-insensitive substring with `%` and `_` literal (`SearchText`), unbounded; notes and tags match only for `WORK_EXECUTE` | — |
| Next action title | trimmed, ≤ 200, one line, required | `@NotBlank @Size(200)`, no line break (it becomes an email subject) | banner |
| Next action detail | trimmed, ≤ 500 | `@Size(500)` | banner |
| Note body | the note editor's Markdown, trimmed, mentions written as tokens, ≤ 10000 stored (held under the box) | `@Size(10000)`; required unless the log has an outcome (400 "Write the note" on `body`); an edit that sends none keeps the words held; V224's CHECK | toast |
| Log's outcome (call, WhatsApp) (#1337) | optional chips (a second press takes it back): Connected · Left voicemail · No answer · Wrong number for a call, Sent a message · They replied for WhatsApp; with one picked Save needs no words; the log-it tray's chips save at once (Connected opens the composer) | an unknown token 400 "That is not a valid note outcome" on `outcome`; one of its own kind's, else 400 "That outcome doesn't fit this kind of note" on `outcome`; an edit that sends none keeps it while the kind still holds it, an empty token clears it; V224's CHECK | toast |
| Note format | `markdown` from the editor | `ApiValueEnum`, plain when absent (a door's note is always plain): 400 "That is not a valid note format" | toast |
| Note kind | none on the Notes tabs (plain); Call, LinkedIn, WhatsApp or Meeting in Log call / Log LinkedIn / Log WhatsApp / Log meeting; the extension's chips leave out Email | `ApiValueEnum`, plain when absent: 400 "That is not a valid note kind"; `email` on a new note, or onto a note that was not one, 400 on `kind` | toast |
| Log's when (call, LinkedIn, WhatsApp, meeting) | date and time, now unless changed; never past today in the picker, and a time later than now flagged under When with Save held | `occurredAt` no later than now + 5 min, never on a plain note: 400 on `occurredAt` / `kind` | toast |
| Log's title | optional, one line, ≤ 200 (line breaks become spaces) | `@Size(200)`, no line break: 400 on `title` | toast |
| Log meeting's "Which meeting" | the person's Uncava meetings already begun — calendar meetings and calls known only from their recording — newest first, or Outside Uncava; a logged call (a phone call) is asked none | `meetingId` or `recordingId`, never both, on a meeting note only, this person's, already begun; a recording only on a note about its own position: 400 on `meetingId` | toast |
| Note scope, a position's drawer | This position (default) or All positions, sent as `allPositions` | `allPositions: true` files it about no position; `projectId` not read; neither read on an edit; both together 400 | toast |
| Note position, Candidates page | "About" select of the person's positions | `projectId` needs that position's `WORK_EXECUTE` (403) and a mapping there (404); with `allPositions: true` 400 | toast |
| Another position's note, from a position | not listed | 404 on edit, pin, delete, restore and a task's `noteId` | toast |
| Company note body | the note editor's Markdown, ≤ 10000 stored (held under the box) | `@NotBlank @Size(10000)`; V143's CHECK; kind and format as a person's | toast |
| Company note, change / delete / restore | Edit, Delete (Undo) offered to its author or an admin | else `COMPANY_NOTE_NOT_YOURS` (403); a client seat 403 on every notes route | toast |
| Delete / restore a note | Delete at once, Undo on the toast | author or `WORKSPACE_MANAGE`, else `PERSON_NOTE_NOT_YOURS` (403); restore of a purged note 404; a live note answers as it is | toast |
| Assessment score | stepper 0–10 or unscored | `@Min(0) @Max(10)`, null allowed | toast |
| Assessment evidence | `maxLength` 2000 | `@Size(2000)` | toast |
| Assessment report section | `maxLength` 4000 | `@Size(4000)` each | toast |
| Assessment save | sends the version it opened | `CANDIDATE_ASSESSMENT_STALE` (409) on any other | banner, Reload, keeping mine |
| Assess with AI | disabled while changes are unsaved or nothing is left open | `CANDIDATE_ASSESSMENT_NO_CRITERIA`, `CANDIDATE_ASSESSMENT_NOTHING_OPEN` (409); `AI_UNAVAILABLE` (502); a blocked prompt `VALIDATION_FAILED` | toast |
| Ranking technical share | slider 0–100, steps of 5 (the brief's own share kept exactly) | `@Min(0) @Max(100)` | — |
| Ranking competency weight | slider 0–100 per competency; a changed group must total 100% | `@Min(0) @Max(100)` each; a changed group off 100 is `VALIDATION_FAILED` on `weights` | inline under the group, Save held |
| Ranking scenario rationale | `maxLength` 1000 | `@Size(1000)`, blank kept as none | toast |
| Ranking scenario save | sends the version it opened and every competency of the brief | `RANKING_SCENARIO_STALE` (409) on another version; `RANKING_BRIEF_CHANGED` (409) when the competencies differ | banner, Reload, keeping mine / reload and re-seed |

### Find executives

| Field | Client | Server | Shown as |
|---|---|---|---|
| Title words | trimmed; ≤ 12 title words, a repeat ignored; an abbreviation such as CIO kept as a title on its own | ≤ 12 × 60 (`@Size`); cleaned by `SearchWords` — brackets, quotes and capital AND/OR/NOT dropped, a level-only word or one over three words dropped | toast |
| Leave out | trimmed; ≤ 4 words | ≤ 4 × 60; a word the search itself looks for is dropped | toast |
| Where | countries from the catalog | ≤ 12 two-letter codes (`@Pattern`) | toast |
| Profiles bought per company | 3, 5 or 10 | any other number is read as 3 | — |
| Companies | the ticked ones, ≤ the cap (`max-companies-per-run`, 10), each In universe | `EXECUTIVE_SOURCING_TOO_MANY_COMPANIES`; a company of another stage `VALIDATION_FAILED` on `triageCompanyIds` | toast |
| Add | ≤ 50 ticked | `@NotEmpty @Size(50)`; someone no search of this position found is counted `notFound`, never filed | toast |

### Import, export, outreach, assistant
| Field | Client | Server | Shown as |
|---|---|---|---|
| Import file | — | ≤ 10 MB, ≤ 5000 rows, type by bytes | sentence |
| ☐ Import cells | — | bypass the drawer's rules; dropped silently (a currency no ISO code reads as is not written; an email cell not shaped like an address is dropped, never matched on; a row's currency and package figures are not written over a held expected package in another currency, or in none) | row list (leaks internal text; a database race reads as a fixed sentence) |
| Import "New column" name | Import held while blank | blank label defines nothing | field |
| Import enrichment box | ticked by default; disabled + unticked with no mapped LinkedIn column or over `autoEnrichLimit` links; warns over `allowanceLeft` | absent = no; over `spreadsheet-import.max-auto-enrich` distinct links `IMPORT_ENRICHMENT_TOO_LARGE` (field `enrich`), over fair use `FAIR_USE_REACHED`, both before any row is written | field |
| Export cells | — | formula starters defused | — |
| ☐ Import template headers | — | not defused | — |
| Sequence steps | ≤ 3; once anyone is on it, Add step and Remove are withheld | 1–3, delays, window ordering; adding or removing a step once anyone is on it is `OUTREACH_SEQUENCE_STEPS_FIXED` | field / toast |
| Sequence step signature | a step whose body (or first subject) holds `{{signature}}` says Include signature adds it, and Save waits | refused on `steps[i].body` / `steps[0].subject` (`VALIDATION_FAILED`, `SignatureTokenRefusal`) | field |
| Add to sequence signature | Include signature, ticked for the default; a picker where more than one is kept | `signatureId` one of the sender's own in this workspace (`EMAIL_SIGNATURE_NOT_FOUND`), checked before anything is written | toast |
| Sequence step from template | a template past 5,000 characters as plain text is offered disabled, saying so; replacing words asks first | — (a copy: the step's own `@Size(5000)` holds) | inline |
| Sequence step saved as template | a step using `{{opener}}`, or with no words, is refused in the dialog, saying why | the template's own rows above | dialog |
| ☐ Sequence subject | — | CR/LF accepted | fails at send |
| Own email: to | one of the person's addresses, offered as a list (one is shown as text); the composer locks with none on file or do not contact | ≤ 320; on the person's record (`OUTREACH_ADDRESS_NOT_ON_FILE`), not do not contact (`OUTREACH_DO_NOT_CONTACT`) | sentence |
| Own email: subject | a first email's Send now and Schedule stay disabled until it has one; a reply shows its thread's, read-only | required for a first email, ≤ 200, one line; a reply keeps its thread's; a first email's variables filled on one line (`renderLine`), and refused if that leaves it empty | field |
| Own email: body | Send now and Schedule stay disabled while it is empty or past 10,000 characters, which says so under the editor | 1–10,000, Markdown; raw HTML sent as text, links http/https/mailto | field |
| Own email: send at | a day and a half hour in the sender's profile zone; the picker's button refuses no day, a time already past and one more than 60 days ahead | ahead of now, ≤ 60 days; none is now, refused at the day's cap (`OUTREACH_DAILY_CAP_REACHED`) | field / sentence |
| Own email: attachments | Attach offers their documents and an upload (the picker filters to the accepted types); the chips say past the count, a file's size or the total, and Send now and Schedule stay disabled until it is fixed | ≤ `max-files` (5, `OUTREACH_TOO_MANY_ATTACHMENTS`), each ≤ `max-file-bytes` (3,000,000, `FILE_TOO_LARGE`), together ≤ `max-total-bytes` (10 MB, `OUTREACH_ATTACHMENTS_TOO_LARGE`); an upload's bytes match its name (`UNSUPPORTED_FILE_TYPE`); a document version on this person (404) | sentence |
| Own email: variables | the line under the editor names each variable no email fills and each with nothing on file and no fallback ("Fill in or remove 1 variable to send: {{location}} has nothing on file"), from the conversation read's `composer.tokens`, and Send now and Schedule wait | the six and `bookingLink` only, in a first email's subject and the body; an unknown one, `{{opener}}`, or one with no value and no fallback is `OUTREACH_TOKENS_UNFILLED` (409, `tokens` naming them), after which the composer reads the conversation again | sentence |
| Own email: template | Templates applies one: into an empty editor it is the body, into words it goes in at the cursor; a first email takes its subject only while its own is empty, a reply never | `templateId` recorded only where the sender may see that template in this workspace, otherwise null — never a refusal | — |
| Own email: reply in thread | offered only where the conversation read names a reply subject (`composer.replySubject`) | a thread this mailbox wrote to them in and can still write into (`OUTREACH_THREAD_UNAVAILABLE`) | sentence |
| Book a call: time | dragged on the week or typed into Pick a time; the footer says why Send invite is off (off the five-minute mark, under 5 min or over 8 hr, past, beyond the last day, over a busy time) and notes a time outside working hours without refusing it | a five-minute mark, 5–480 minutes, ≥ 5 minutes ahead, ≤ 6 months (`MEETING_SLOT_INVALID`); clear of the calendar (`MEETING_SLOT_TAKEN`) | footer sentence / toast |
| Booking link: time | the page's own half hours | on the half hour, inside the consultant's working hours, ≥ 1 hour ahead, ≤ 60 days (`MEETING_SLOT_INVALID`); clear of the calendar (`MEETING_SLOT_TAKEN`) | sentence |
| Notetaker: Send now / Join at start (the call's Notetaker & questions panel) | Send now on a call not in `callDayMeetingIds` (its day not begun in the caller's zone) asks first; Join at start only while the start is more than 2 minutes away | the call still open (`NOTETAKER_MEETING_OVER`); Send now: no earlier call or other bot on the link (`NOTETAKER_LINK_IN_USE`), a free at-once bot (`NOTETAKER_BUSY`) | toast |
| Notetaker: Start now instead (Join now) | only on a bot scheduled ahead, its `join_at` more than 2 minutes away, on the call's day | the same, plus a bot still waiting (`NOTETAKER_NOT_CHANGEABLE`) | toast |
| Notetaker: End & file notes | only while recording, asked first | recording (`NOTETAKER_NOT_RECORDING`); Recall took it out (`NOTETAKER_END_FAILED`); a Remove after it is `NOTETAKER_NOT_CHANGEABLE` | toast |
| Suggest changes: notice period (edited) | the five options as a select | one of None, 1, 2, 3 or 6 months | under the change's row |
| Suggest changes: location (edited) | city input (`maxLength` 120) and the country box | country the catalog resolves; city ≤ 120 | under the change's row |
| Suggest changes: motivation, expected package, task (edited) | text box (`maxLength` 1,000; a task one line, 200) | not blank; ≤ 1,000 (a task ≤ 200, one line); the Motivation section ≤ 4,000 after the call's words are added | under the change's row; nothing is saved |
| Suggest changes: package | one tick per figure; unticking every figure unticks the change | at least one figure; a known three-letter currency; figures ≥ 0; not over a figure held in another currency, nor while an expected package is held in another currency or in none (`NOTETAKER_SUGGESTION_UNAVAILABLE`) | under the change's row / toast |
| Interview plan: a question | text box in place, `maxLength` 140, one row | not blank; ≤ 400 (a plan saved before the one-line rule still saves); ≤ 40 questions in a plan; a drafted question is cut to 120 at a word; Save stays off while one is blank | under the field / toast |
| ☐ Assistant question | no `maxLength` | ≤ 4000 | nothing shown |
