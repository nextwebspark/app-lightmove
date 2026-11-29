# Data migration — bringing a firm's history in from another system

**Status: proposed** (2026-11-29). Design only: no engine, no Flyway migration, no public page. Every V-number,
table, class and error code below that does not exist yet is marked *proposed*; take the next free migration number
when one is written (`apps/api/src/main/resources/db/migration/`).

## 1. Purpose and decision

A search firm that moves to Uncava arrives with years of people, companies, clients, positions and notes in another
system. Today the only way in is the per-position spreadsheet import, which keeps the current state of one position
and nothing of its history. A firm will not switch on those terms.

**Decision (product owner):** Uncava offers an **assisted migration service**. The firm extracts its data, Uncava
loads it into a trial workspace, the firm checks and signs off, Uncava loads it for real at cutover. Price, timeline
and contact are not decided: [migration price], [standard timeline], [migration contact].

This doc designs the offer, the package a firm (or Uncava) fills, the data protection position, the engine, and the
features the engine needs that do not exist yet.

## 2. How other platforms do it

| Platform | What they offer |
|---|---|
| Clockwork | Migration services with a mapping worksheet; a hard cutover date |
| Loxo | Free migration of people, companies and jobs on standard fields; custom fields and cleanup out of scope; duplicates carried across as they are |
| Ezekia | A free CSV import that loses richness, or an assisted migration from a full extract, about 4 weeks after the data arrives |
| Invenias (Bullhorn) | Fixed-price full migration; has moved firms off FileFinder, Encore and Bond Adapt |
| FileFinder | Basic / Standard / Advanced tiers; customer sign-off; cleanup and de-duplication charged extra |
| Bullhorn | Consult → test migration in a sandbox → sign-off → cutover; a CV-only option |
| Greenhouse | Active candidates first, then history; 4–6 weeks |
| Ashby | API-based migration from Greenhouse; CSV as the fallback |

**The common shape:** a self-serve CSV tier, and an assisted tier from a full extract. Mapping → trial load →
sign-off → cutover → delta, in 2–6 weeks. Cleanup and de-duplication are the part vendors scope out or charge for.

## 3. What Uncava can do today, and the gaps

| Entity | Today's write path | Gap for a migration |
|---|---|---|
| People (talent pool) | Only through a position: `CandidateService.add` takes a `projectId`; `CandidatePoolController` has no create route. Import: `ProjectImportController` (`/api/v1/projects/{projectId}/import/{template,preview,commit}`) | No workspace-wide import. A person nobody placed on a position cannot be founded at all |
| Companies | Per position: `TriageCompanyService` via the import or the drawer; imported companies are `source = 'CSV'`, `apollo_account_id` NULL, deduped by name | Never resolved to the universe on import (`docs/spreadsheet-import.md`, "Out of scope"). `ApolloCompanyQueryService.matchEmployer` matches by LinkedIn slug, then a unique exact name; no domain match exists |
| Matching | `PersonMatcher.find`: LinkedIn profile slug, then a non-role email whose holder's name agrees (`PersonNames`); never a phone or a name alone | Fit for a migration as it stands. The soft name-at-employer check (`possibleDuplicates`, 409 `CANDIDATE_POSSIBLE_DUPLICATE`) runs on the hand-typed add only |
| Merge | Designed as Phase 4b-2 (`docs/candidate-crm.md`): merge-preview, merge, `PoolView.DUPLICATES` | **Not built.** Duplicates a migration carries in cannot be folded afterwards |
| Positions | One at a time on screen; public API `POST /projects` (with `newClientName`) | No dated history: `created_at` is the load time, archive is now |
| Stage and status | `CandidateService.changeStatus`; the workspace catalog is `app_lm_workspace_candidate_stage` / `_status` (V131) | `PersonActivityRecorder` writes every line at now. No backdated stage move |
| Notes | `WritePersonNoteRequest.occurredAt` on the screen route, checked by `LoggedNoteRules` | Only logged kinds (call, meeting, email, LinkedIn, WhatsApp) take a time; a `GENERAL` note refuses one. The public API's `PublicNewNote` has no time. `author_user_id` is `NOT NULL` (V96): a leaver cannot author |
| Email history | Bodies are stored only for threads Uncava started (`docs/outreach-conversations.md`) | No import of past email threads |
| Meetings | `MeetingBackfill` reads a newly connected calendar 90 days either side of today | Nothing older |
| Documents | `PersonDocumentService`, one file per call, 20 MB (`lightmove.person-documents.*`; 50 per person, 20 versions) | No bulk load |
| Tasks | `CreateTaskRequest`, one at a time, assignee must be a member | No closed or historic tasks |
| Assessments | Scorecards (V135) | No import |
| Clients / business units | `POST /api/v1/clients` one at a time (`CLIENT_RECORD_MANAGE`); `newClientName` on the public `POST /projects` | No bulk path |
| Client contacts | `POST /clients/{id}/representatives` invites; `app_lm_client_representative.status` is `INVITED` / `ACTIVE` / `REVOKED` (V15) | No record without an invitation email |
| Users | Invitation-only by design (`InviteRequest`, one address per call) | No bulk invite; no way to name a leaver |
| Tags | Workspace catalog `app_lm_workspace_candidate_tag`, `app_lm_person_tag` (V98); the public API attaches existing tags only | No catalog import |
| Custom fields | Per position only: `app_lm_project_custom_column` (V45), the `custom_fields` bag (V46), `lightmove.custom-column.max-per-project` 40 | No firm-wide field on a person |
| Suppressions | `POST /api/v1/workspace/suppressions` (`WORKSPACE_MANAGE`), one entry per call, hashed (V195); `SuppressionGate` refuses a suppressed person on every door (409 `PERSON_SUPPRESSED`) | No bulk load; must precede people |
| Lawful basis, consent, notice | Per person: `PUT /candidates/{id}/lawful-basis`, `POST …/consents/recorded` (`answeredOn`), `POST …/privacy-notice/marked` (`notifiedOn`); all behind `DATA_PROTECTION_ENABLED` | Not on any import; one person per call |
| Provenance | `CandidateSource.CSV` / `ContactSource.CSV` | No original system, original id or original date |

**The import's own limits** (`lightmove.spreadsheet-import.*`): CSV/XLSX/XLS, 10 MB, 5000 rows; fixed fields
(`ImportTargetField`); `HeuristicColumnMatcher` then `ColumnMappingProposer` (headers and value shapes only); unknown
columns become custom columns; the commit is deliberately not `@Transactional` and reports `rowErrors`; no undo; one
`SPREADSHEET_IMPORTED` project event; enrichment ticked by default, capped at `max-auto-enrich` 250
(`ImportEnrichmentWorker`, V225).

**The public API is not the engine.** Writes need `PUBLIC_API_WRITES_ENABLED` and the workspace's own switch, run at
`lightmove.public-api.requests-per-minute` 60 per key, and write current state only. `imports:write` is planned and
not offered (`docs/architecture/api-mcp-write-access-plan.md`).

**Reusable, as patterns only.** `ops/cloudsql/copy-database.sh` and `ops/gcp/copy-documents-bucket.sh` copy a whole
Uncava database or bucket between our own projects; neither reads a customer's extract. What carries over: COPY under
`app.rls_maintenance` because forced RLS blocks a plain dump, byte-for-byte verification, and "run `copy` again at
cutover for the delta". Exports a firm leaving us, or checking a load, can use: the workspace ZIP
(`POST /workspace/exports`, `WorkspaceArchiveWriter`), the Candidates CSV, a stage's CSV, the consent register, and the
subject access ZIP.

**Stale references found while checking.** `docs/candidate-crm.md` numbers the merge **V99**, which `V99__outreach_mailbox`
took; the merge needs the next free number. `docs/spreadsheet-import.md` says custom columns are V42/V43; the files are
V45/V46.

## 4. The offer

### Self-serve, today

The per-position spreadsheet import, with its template (`GET /projects/{projectId}/import/template`). Right for a firm
bringing a few live searches, wrong for a history. The help page should say so plainly and point to the assisted tier.

### Assisted migration, step by step

| # | Step | Firm | Uncava | Done when |
|---|---|---|---|---|
| 1 | **Discovery and mapping worksheet** | Names the source system, volumes, who owns what, which records to leave behind | Sends the worksheet: source fields → package columns, statuses → the workspace's stages and statuses, exit reasons, tags, users → members or leavers | The firm signs the worksheet |
| 2 | **Extract** | Obtains a full extract from the old vendor (its right, the vendor's job) and sends it over [secure transfer channel] | Converts it into the package (§6), or checks the firm's own conversion | Package passes the dry run's format checks |
| 3 | **Trial load** | — | Loads into a separate trial workspace, enrichment off, no email sent | Validation report issued |
| 4 | **Validation and sign-off** | Checks the reconciliation counts and spot-checks 20 random records per entity against the old system; lists fixes | Fixes mapping, reloads the trial | The firm signs off in writing |
| 5 | **Freeze and cutover** | Stops writing in the old system at the agreed hour; invites the team | Loads the signed package into the live workspace | Counts match the trial's |
| 6 | **Delta load** | Extracts what changed between extract and freeze | Loads it; the upsert by source id makes it a re-run, not a second copy | Delta counts reconciled |
| 7 | **Decommission** | Ends the old contract; deletes the old data or keeps it under its own retention | Deletes the extract, the package and the trial workspace within [N] days; confirms in writing | Deletion confirmed |

**Roles.** The firm is the controller and owns the decisions: what comes across, what is left behind, every mapping
choice, the sign-off. Uncava is the processor and does the conversion, the loads and the reports. Uncava never cleans
or de-duplicates by judgement; it reports candidates for merge and the firm decides.

**Commercials.** Price [migration price]; included volume [records included]; cleanup and de-duplication
[included / extra]; standard timeline [N weeks from receipt of the extract]; contact [migration contact].

## 5. Data protection position

- **Controller and processor.** The firm stays controller of every record; Uncava processes under the Art. 28 DPA
  the firm already signs ([DPA reference]). The migration is a processing instruction under it, named in the signed
  worksheet. The extract and package are personal data in transit and at rest: [secure transfer channel], encrypted,
  deleted at step 7.
- **Minimisation.** The worksheet asks the firm to leave behind what it no longer needs: people past its own retention
  period, never contacted, with no live or recent position. A migration is the cheapest moment to drop them, and
  Uncava's retention review would otherwise ask the same question on day one.
- **Suppressions first.** The old system's do-not-contact, objection and erasure lists load before any person, so
  `SuppressionGate` refuses an erased person on the very row that would bring them back. A person on the list is
  reported as skipped, never loaded.
- **Lawful basis and consent carried with their dates.** Each person's basis (`app_lm_person.lawful_basis`, V218), each
  consent with its answer date (as `RecordConsentRequest.answeredOn` does), and the date the person was last told
  (as `MarkNotifiedRequest.notifiedOn` does, under a proposed `MIGRATED` channel rather than `MARKED_BY_HAND`).
- **Retention from the original dates, with a hold.** Both clocks read Uncava's own dates today: the review
  (`CandidateRetentionService`, `lightmove.retention.candidate-months` 24) reads `greatest(last activity, kept, created)`,
  and `NeverContactedErasure` (6 months, only with `RETENTION_ENABLED` and `DATA_PROTECTION_ENABLED`) erases anyone
  added before the cutoff with no contact on record. Loaded naively, a migration restarts every clock. Loaded with
  original dates and no contact history, it is worse: the nightly pass could erase much of the batch the first night.
  So: the clocks read the original dates (§7), past contact loads as contact-kind notes so it counts as contact, and a
  batch is held out of automatic erasure for [hold period] after cutover while the firm works its review.
- **Privacy notice wording.** `PrivacyNoticeWording.sourceOf` says a `CSV` person came from "a list our team imported
  from its own research", which is wrong for a firm's own long-held records. A proposed `MIGRATED` door says the details
  come from the firm's own records, kept since the original date. Counsel to confirm the wording [counsel review].
- **The notice campaign.** People never told need an Art. 14 notice. The bulk route takes 500 per call and
  `lightmove.data-protection.privacy-notices-per-day` caps a workspace at 500 a day: 20,000 untold people take
  40 days. Proposed: a per-workspace cap raised for a migration window [raised cap, window length], set by Uncava
  support, and the campaign ordered by who has gone longest untold. Whether people the old system already told need
  telling again is a question for counsel [counsel review].
- **What is left behind.** The firm confirms in the worksheet how it erases the records it chose not to migrate; the
  old vendor's deletion is the firm's to request. Uncava deletes its own copies of the extract at step 7.
- **Region.** Workspace data is stored in Cloud SQL and the documents bucket; the target is the EU (`europe-west4`,
  `uncava-prod`), but until the EU cutover the live stack is still `us-central1` (CLAUDE.md, Database). Vertex AI runs
  at `global` (`docs/gdpr/residency-adr.md`, decision F4). The engine sends no record to a model; a mapping proposal,
  if used, sends headers only, as `ColumnMappingProposer` does.

## 6. The Uncava migration package

**One folder**: UTF-8 CSVs (RFC 4180, comma, one header row), `documents.zip`, and `manifest.json`. Every row has a
`source_id`, unique within its file and stable across extracts (the delta depends on it). Rows refer to each other by
source id (`person_source_id`, `position_source_id`…), never by name. Dates are ISO 8601 with an offset. A blank cell
means unknown, never "clear it". A file not needed is left out; only `people.csv` is required.

| File | One row per | Key columns |
|---|---|---|
| `manifest.json` | the package | `format_version`, `source_system`, `extracted_at`, `source_time_zone`, per file its row count and SHA-256, the signed mappings (status → stage/status key, exit reason, lawful basis, tag), `leave_behind_rule` |
| `suppressions.csv` | suppressed key | `source_id`, `linkedin_url`, `email`, `reason` (`erased` / `objected` / `manual`), `noted_at` |
| `users_map.csv` | old-system user | `source_id`, `full_name`, `email`, `outcome` (`member` / `former_colleague`), `role` (`admin` / `member`) |
| `custom_fields.csv` | field definition | `source_id`, `applies_to` (`person` / `position_candidate` / `company`), `label`, `type` (TEXT / NUMBER / DATE / BOOLEAN) |
| `clients.csv` | client or business unit | `source_id`, `name`, `domain`, `linkedin_url`, `sector`, `archived_at`, `source_created_at` |
| `client_contacts.csv` | hiring manager / client contact | `source_id`, `client_source_id`, `full_name`, `position`, `email` (recorded, never invited by the load) |
| `companies.csv` | company | `source_id`, `name`, `domain`, `linkedin_url`, `country`, `city`, `industry`, `employees` |
| `people.csv` | person | `source_id`, `full_name`, `linkedin_url`, `email_work`, `email_personal`, `other_emails` (`\|`-separated), `phone_mobile`, `phone_work`, `current_title`, `current_company_source_id`, `location`, `nationality`, `gender`, `owner_user_source_id`, `do_not_contact`, `lawful_basis`, `notified_on`, `source_created_at`, `source_created_by`, `cf_<field source_id>`… |
| `consents.csv` | consent answer | `source_id`, `person_source_id`, `purpose`, `answer`, `answered_on`, `position_source_id` |
| `positions.csv` | position | `source_id`, `title`, `client_source_id`, `lead_user_source_id`, `opened_at`, `closed_at`, `confidential`, `brief_text` |
| `position_candidates.csv` | person on a position | `source_id`, `position_source_id`, `person_source_id`, `company_source_id`, `title_at_the_time`, `status` (mapped key), `exit_reason`, `added_at`, `added_by_user_source_id`, `cf_<field source_id>`… |
| `stage_history.csv` | status move | `source_id`, `position_candidate_source_id`, `from_status`, `to_status`, `moved_at`, `moved_by_user_source_id` |
| `notes.csv` | note, call, meeting or email logged | `source_id`, `person_source_id`, `position_source_id`, `kind` (general / call / meeting / email / linkedin / whatsapp), `body`, `occurred_at`, `author_user_source_id`, `outcome` |
| `tasks.csv` | task | `source_id`, `person_source_id`, `position_source_id`, `title`, `due_at`, `done_at`, `assignee_user_source_id` |
| `tags.csv` / `person_tags.csv` | tag / tag on a person | `source_id`, `label` / `person_source_id`, `tag_source_id` |
| `documents.csv` | file in `documents.zip` | `source_id`, `person_source_id`, `kind` (cv / cover_letter / reference / other), `path_in_zip`, `filename`, `uploaded_at`, `sha256` |

**Companies resolve to the universe where they safely can.** A company with a LinkedIn page that
`ApolloCompanyQueryService.matchEmployer` finds is stored as that `apollo_account_id` plus a write-time snapshot, as
every other door does (CLAUDE.md, Database). A domain match against the universe is new and proposed; an exact unique
name is trusted only as `matchEmployer` already trusts it. Anything else is a CSV company with the package's own
snapshot. Never a foreign key into `app_lm_apollo_companies`, never a fuzzy name.

## 7. Engine design (proposed)

**An ops-run job, not the public API.** A Spring component started by Uncava support (a platform route under
`/api/v1/platform/**` or a command-line runner, decided in increment 1), reading a package from a private bucket path.
It has no principal, so every unit of work opens `WorkspaceScope.run(workspaceId, …)` for the target workspace, and
forced RLS (`core/tenant`) stays the backstop.

**Tables (proposed, next free V-number):**

| Table / column | Holds |
|---|---|
| `app_lm_migration_batch` | `id`, `workspace_id`, `source_system`, `kind` (`dry_run` / `trial` / `live` / `delta`), `manifest_sha256`, `state`, `report jsonb`, counts, `started_by`, times |
| `app_lm_migration_record` | `workspace_id`, `batch_id`, `source_system`, `entity`, `source_id`, `target_id`, `row_sha256`; unique on (`workspace_id`, `source_system`, `entity`, `source_id`) |
| `source_system`, `source_created_at` on `app_lm_person`, `app_lm_project`, `app_lm_project_candidate`, `app_lm_person_note`, `app_lm_person_document`, `app_lm_task` | what the screens and the retention clocks date from |

The record table carries `source_id` so the screens' tables gain two columns each, not three, and rollback by batch
reads one table. Every new table is a tenant table: RLS forced (`TenantTableGuard` refuses the boot otherwise), a row in
`docs/gdpr/retention-schedule.md` (`RetentionScheduleCoverageTest`), new person columns declared in
`docs/gdpr/subject-access-export.md` (`SubjectAccessCoverageTest`).

**Idempotent upsert.** Each row is looked up by (`workspace`, `source_system`, `entity`, `source_id`). Absent: created
and recorded. Present with the same `row_sha256`: skipped. Present and changed: updated with the spreadsheet import's
rule, a blank never clears a value. So a delta load is the same command on a newer package.

**Dry run first, always.** Parses, checks references, resolves companies and people, and writes nothing but the batch
and its report: counts per entity (new / matched / updated / skipped), every refused row with its reason, people
matched to an existing person and how (`PersonMatcher` key), possible duplicates by name at employer, suppressed rows,
unmapped statuses, oversize documents. The same report is the trial's validation report.

**Rollback by batch.** Deletes, in reverse load order, every target a batch created and nothing it only matched or
updated; erases people through `PersonErasureService` so their contacts, documents and files go the way an erasure
sends them, with `suppress` false (a rollback is not the person's request). A batch whose rows were since edited by the firm is refused rather than
half undone [confirm with product owner].

**Load order.** Suppressions → users map → custom field definitions → clients → client contacts → companies →
people (contacts, tags, lawful basis, consents, notice dates) → positions → position candidates → stage history →
notes → tasks → documents. Each row in its own transaction, as the import does and for its reason
(`docs/spreadsheet-import.md`, "Neither import method is `@Transactional`").

**Reuse, not a second write path.**

- People through `CandidateService`'s filing and `PersonMatcher`, with a new pool-only door (no position).
- Companies through `TriageCompanyService`, resolved first as in §6.
- Documents through `PersonDocumentService` and `DocumentStore`, the ZIP streamed entry by entry, each checked
  against its `sha256`.
- Backdating as `LoggedNoteRules` already does it: an original time is accepted only on the migration's own door,
  never in the future, and a `GENERAL` note gains `source_created_at` instead of an `occurredAt`.
- Stage history as `STATUS_CHANGED` activity lines with their original time and actor.
- A leaver as an author with no account: `author_user_id` nullable on migrated rows, with the name kept beside it.
- **Enrichment off.** No `app_lm_import_enrichment_item` is queued and no AI inference runs on a migrated person; the
  firm can research people afterwards like any others.
- **No email is sent.** Not a notice, not an invitation, not a mention notification.
- **Audit.** Proposed events `MIGRATION_BATCH_STARTED`, `MIGRATION_BATCH_LOADED`, `MIGRATION_BATCH_ROLLED_BACK`, by
  id and counts only, in the workspace audit log; a proposed `MIGRATED` person activity kind (V98's idiom for the
  check constraint) as the first line of each person's timeline.

## 8. Feature backlog

### P1 — needed before the first real migration

| Feature | Why (the gap) | Extends |
|---|---|---|
| **Workspace-wide import**: found a person with no position | Every person enters through a position today (§3) | `CandidateService`, `PersonMatcher`, `dataimport` |
| **Kept history**: dated stage moves; notes, calls and meetings with original date and author; original created dates; a leaver shown as "Former colleague: {name}" without an account | `PersonActivityRecorder` writes at now; `author_user_id` is `NOT NULL`; only logged notes take a time | `PersonActivityRecorder`, `LoggedNoteRules`, V96's note table |
| **Provenance**: `source_system`, `source_id`, `source_created_at` | `CandidateSource.CSV` says nothing of where or when | `CandidateSource`, `PrivacyNoticeWording`, §7 tables |
| **Dry run and validation report** | The import reports `rowErrors` after it has written | `ProjectImportService`'s preview/commit split |
| **Undo by batch** | The import has no undo | `PersonErasureService`, §7 record table |
| **Merge and a duplicate review queue** (Phase 4b-2) | A migration carries duplicates; nothing folds them | `docs/candidate-crm.md` Phase 4b-2, `PersonMatcher.possibleDuplicates` |
| **Bulk documents**: a ZIP matched by source id, then email, then filename | One file per call | `PersonDocumentService`, `DocumentStore` |
| **Data protection carried over**: suppressions first, lawful basis and consent dates, notified dates, the `MIGRATED` notice wording, retention from original dates with a hold, a raised notice cap for the migration window | §5 | `SuppressionListService`, `PersonPrivacyService`, `PersonConsentService`, `CandidateRetentionService`, `NeverContactedErasure`, `docs/gdpr/privacy-notices-923.md` |

### P2 — makes the service repeatable

| Feature | Why | Extends |
|---|---|---|
| **Trial workspace** made and deleted by Uncava support, never billed | Step 3 needs somewhere that is not the live workspace | `POST /workspaces`, the platform console's workspace lifecycle |
| **Saved mappings per source system**, proposed then confirmed by a person | Each firm on the same old system maps the same headers | `HeuristicColumnMatcher`, `ColumnMappingProposer` |
| **Migration progress page for the firm**: checklist, reconciliation counts, 20 random records per entity to spot-check | Sign-off needs something the firm can read without us | §7 batch report; needs a mockup in `uncava-design` first |
| **Delta load at cutover** | The freeze leaves a gap since the extract | §7 upsert |
| **Bulk team invite from CSV**, with roles and owner mapping | `InviteRequest` takes one address | `workspace` invitations |
| **Firm-wide custom fields on a person** | Custom columns are per position (V45/V46) | `customcolumn`, `CustomColumnService.applyTo` |
| **Client contacts without an invitation** | `app_lm_client_representative` knows only `INVITED` / `ACTIVE` / `REVOKED` | V15's table |
| **Enrichment off during a load** | The import ticks it by default | `ImportEnrichmentService` |

### P3 — later

| Feature | Why | Extends |
|---|---|---|
| **Import API** (`imports:write`) with a migration-tier rate limit | Vendor-to-vendor migrations (Ashby's way); 60 req/min is too slow | `docs/architecture/api-mcp-write-access-plan.md` increment 16 |
| **Past email threads back-filled from a connected mailbox** | Only Uncava-started threads are stored | `OutreachInboxService`, `docs/outreach-conversations.md` |
| **Past assessments as read-only historical records** | Scorecards (V135) are live only | the candidate scorecard |
| **CV parsing** into the person's fields | Bullhorn's CV-only tier; many old systems hold little else | `PersonDocumentService`, `docs/candidate-documents.md` |

## 9. Increments and open questions

One entity group per PR, each with its tests, each loadable into a trial workspace on its own:

1. Batch and record tables, the package reader, the dry run and its report; suppressions loaded.
2. Data protection: the `MIGRATED` door and its wording, carried basis, consents and notified dates, retention reading
   original dates, the erasure hold, the notice cap override.
3. Users map (members invited by the firm, leavers named), clients, client contacts as records.
4. Companies with universe resolution.
5. People, pool-only, with contacts, tags and firm-wide custom fields.
6. Positions, position candidates and stage history.
7. Notes and tasks with original dates and authors.
8. Documents from the ZIP.
9. Rollback by batch; delta load.
10. Merge (Phase 4b-2), which can land any time before the first live load.

No firm's real data is loaded until 1–9 are merged and deployed. A trial on synthetic data can follow increment 5.

**Open questions for the product owner:**

- Price, included volume, timeline and contact: [migration price], [records included], [N weeks], [migration contact].
- Is cleanup or de-duplication ever ours to do, or always the firm's decision on our report?
- Which source systems first: [first source systems]?
- Does a trial workspace count against seats or billing?
- A leaver's label: "Former colleague: {name}" (this brief) or the existing "Former member" an account deletion shows?
  The glossary should hold one.
- Are migrated client contacts ever invited by the load, or always by the firm afterwards?
- Adding `MIGRATED` to `CandidateSource` changes a wire enum the public API and MCP read; is that acceptable, or does
  provenance stay off the door?
- The raised notice cap and the window: [raised cap], [window length]. And counsel's answer on re-notifying people the
  old system already told [counsel review].
- How long a batch is held out of automatic erasure: [hold period].
- Is a rollback refused once the firm has edited migrated rows, or does it undo around the edits?
- Where the extract arrives and how long Uncava may keep it: [secure transfer channel], [N days].
