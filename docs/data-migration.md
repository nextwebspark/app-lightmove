# Data migration from other platforms

A firm that moves to Uncava from another exec-search system expects to bring **everything**: people, companies,
clients and their contacts, positions and pipelines, notes, assessments, documents, tasks, emails and the history
behind them. This doc is the research, the feature-gap catalogue and the **phase tracker** for that work.

Decisions so far:
- **Sources in scope:** Invenias, Bullhorn, Clockwork, Ezekia, Thrive TRM, and generic spreadsheets (including
  LinkedIn Recruiter CSV exports).
- **Managed, not self-serve.** Our team runs each migration from the platform console. The customer reviews a
  sandbox and signs off.
- **Original dates and authors are kept.** A note written in 2019 by a colleague who has since left still reads
  that way.
- **Phased.** Every phase ships on its own, and this file records where each one stands.

Today the only importer is the one-position spreadsheet import (`dataimport`, [spreadsheet-import.md](spreadsheet-import.md)).
It fills one position's companies and candidates and nothing else.

---

## 1. Tracker

| # | Phase | Status | PR | Deployed |
|---|---|---|---|---|
| 0 | Research and plan (this doc) | Shipped | [#1549](https://github.com/nextwebspark/app-lightmove/pull/1549) | — |
| 1 | Import foundation | Shipped | [#1555](https://github.com/nextwebspark/app-lightmove/pull/1555) | — |
| 2 | Migration engine MVP + spreadsheets | In progress | — | — |
| 3 | Bullhorn + Invenias adapters | Not started | — | — |
| 4 | Clockwork + Ezekia + Thrive adapters, delta and cutover | Not started | — | — |
| 5 | Talent pool + duplicate review | Not started | — | — |
| 6 | Companies and client contacts | Not started | — | — |
| 7 | Richer people data | Not started | — | — |
| 8 | Positions, pipeline and assessments | Not started | — | — |
| 9 | Correspondence, meetings, tasks and timeline | Not started | — | — |
| 10 | Long tail | Not started | — | — |

Status is one of **Not started**, **In progress** or **Shipped**. A phase's PR updates its row and ticks its boxes
below.

### Rules every phase follows

- **Deployable alone.** `npm test`, `npm run build` and the e2e matrix (`PROFILE=e2e`) pass. Migrations are
  renumbered above main's head before merge. A screen whose mockup is not signed off ships behind a flag that is off
  by default.
- **Nothing is lost before it has a home.** From Phase 2 on, adapters extract *everything* the source holds into the
  migration bundle. A record Uncava has no table for yet stays in staging, marked **deferred**. The phase that adds
  its home loads it with the same idempotent run. Staging retention is written into the GDPR docs.
- **Mockup first.** A phase with screens starts only once its `../uncava-design/*.dc.html` exists.
- **Each data-home phase (5–10) also** extends the bundle schema and **every adapter** (the five vendor extractors, the spreadsheet adapter and the
  LinkedIn Recruiter CSV adapter), and
  updates [gdpr/retention-schedule.md](gdpr/retention-schedule.md), [gdpr/subject-access-export.md](gdpr/subject-access-export.md),
  [validation-matrix.md](validation-matrix.md), [glossary.md](glossary.md) and
  [architecture/database.md](architecture/database.md).

Phases 1–4 let us run real migrations early with nothing lost, because deferred records wait in staging. Phases 5
and 6 cover the largest volumes with no home today. Phases 7–10 raise fidelity, and can be reordered by customer
demand without breaking each other.

### Phase 0 — Research and plan
- [x] Competitor research: data models and export routes (§2)
- [x] Canonical entity map (§3)
- [x] Feature-gap catalogue (§4)
- [x] Doc reviewed and merged

**Deployable when:** merged. Docs only.

### Phase 1 — Import foundation
No screens. Existing behaviour is unchanged; every new path is reached only from an import. No CHECK constraint is
relaxed: an import writes the same rows a person could.
- [x] F1 External-id map: `app_lm_migration_record` (V262), `MigrationRecords`
- [x] F2 Backdated writes through an `ImportContext` (a plain note's date is its backdated `created_at`; V185's check stays)
- [x] F3 Former-colleague placeholder users: `FORMER_COLLEAGUE` kind, `app_lm_former_colleague` (V262), `FormerColleagues`
- [x] F4 Quiet import mode
- [x] F5 Retention-safe rule for migrated people
- [x] F6 HTML/RTF → Markdown conversion and overflow rule: `ImportedText`
- [x] M1 Migration bundle format v1: [migration-bundle.md](migration-bundle.md), its JSON schema, `BundleValidator`

**Deployable when:** tests prove a normal write still stamps "now" and notifies, and an import-context write keeps
the given date and author, sends nothing, and survives a retention pass. A GENERAL note with a logged time is still
refused, inside an import or not. (`MigrationFoundationIntegrationTest`, `ImportContextTest`, `ImportedTextTest`,
`BundleValidatorTest`.)

**How Phase 2 uses it.** For each record, the loader opens `WorkspaceScope.run(workspaceId, …)`, then
`ImportContext.run(new ImportedWrite(source, sourceTime), …)`, then the record's transaction, in that order, so the
context still holds when the transaction commits and its after-commit listeners run:

- **Dates.** Every `BaseEntity` row written inside takes `sourceTime` as its `created_at` (`@ImportAwareCreationTimestamp`),
  as do `PersonActivity.occurredAt` and `PersonDocumentVersion.uploadedAt`. `ImportedWrite.asOfNow` writes as of now.
  `updated_at` is always the real time.
- **Order.** `ImportContext.call` refuses to open inside a live transaction: the quiet must outlast the commit, when
  webhook events are recorded and bells handed off.
- **Quiet.** Exactly two things are gated: `NotificationRules` writes no bell (so no digest or email follows) and
  `WebhookEventRecorder` records no event. `ThreadContextPropagation` binds the submitter's context, or none, into
  `@Async` work. Enrichment is never set off by a filing that is not a plugin capture, so an import researches nobody
  unless asked, as the spreadsheet import's offer does. Overdue reminders look back two days only, so a migrated task
  long past due never rings.
- **Writes.** A migration writes through entry points made for it, like `PersonNoteService.fileImported`: they refuse
  to run outside an `ImportContext` (`isImporting()`), ask no seat of the author, and check through `ImportedAuthors`
  that the author is a member of the workspace, current or past, or one of its own former colleagues. Each record's
  `MigrationRecords.remember` runs in the same transaction as its write. The batch audit event belongs to the Phase 2
  loader.
- **Retention.** A person's `MigrationRecord` (`MigratedTarget.person`) starts their never-contacted and
  candidate-retention periods at `imported_at`, whatever their backdated `created_at`. It is the first load: a delta
  moves `last_loaded_at` only.
- **Placeholders' names** are cleared at the workspace's purge (`FormerColleagueWorkspacePurge`), not at its deletion,
  so a workspace restored in its grace period keeps its authors.

### Phase 2 — Migration engine MVP + spreadsheets
The first phase that migrates a real customer. Loads into **today's** tables; everything else is deferred. It ships in
four parts, each deployable alone; [migration-console.md](migration-console.md) is the flow and says which part
holds what.
- [ ] M8 Platform-console migration screens (mockup): create migration, upload, map, dry run, reconcile, sign off, go live
  — part 1 has create, upload and check
- [x] M3 Staging tables with forced RLS: `app_lm_migration_staged_record` (V266, part 1)
- [ ] M4 Mapping: fields, statuses and stages (F22), exit reasons, users (F3), tags, custom columns
  — part 2a maps a bundle's fields, statuses with their reasons, users and tags (`app_lm_migration_mapping`, V267);
  creating missing statuses and person custom fields wait
- [ ] M5 Loader: people on positions, contacts, notes, documents, tasks, tags, scorecards
- [ ] M6 Sandbox dry run, reconcile report, recorded sign-off
- [ ] F23 Imported candidacies hidden from client by default
- [ ] Multi-sheet spreadsheet adapter and LinkedIn Recruiter CSV adapter
- [ ] M9 Compliance for staging (coverage tests, purge, log masking)

**Deployable when:** a sample workbook round-trips into a sandbox workspace with a reconcile report showing every
source row as loaded, deferred or rejected-with-reason.

### Phase 3 — Bullhorn + Invenias adapters
- [ ] M2 Extractor CLI module (outside the API)
- [ ] Bullhorn SQL Server backup → bundle, attachments included and checksummed
- [ ] Invenias BACPAC → bundle (Journal, Categories, Programmes, documents)
- [ ] Ops runbook: receiving, restoring, extracting and destroying a customer's backup

**Deployable when:** a synthetic Bullhorn and a synthetic Invenias database extract to a valid bundle and load into
a sandbox with reconciled counts.

### Phase 4 — Clockwork + Ezekia + Thrive adapters, delta and cutover
- [ ] Clockwork API v3 extractor
- [ ] Ezekia API extractor
- [ ] Thrive Harvest API extractor, plus the vendor services export for notes, scorecards and documents
- [ ] Throttling, checkpoints and resume; backoff on 429
- [ ] M7 Freeze → delta → go live; Bullhorn REST and Invenias API as delta sources

**Deployable when:** each extractor runs against recorded API fixtures, and a delta run after a full load changes
only the records that changed.

### Phase 5 — Talent pool + duplicate review
- [ ] F8 People outside any position (mockup)
- [ ] F7 Duplicate review queue and merge (mockup)
- [ ] Load deferred unattached people

### Phase 6 — Companies and client contacts
- [ ] F15 Workspace company directory (mockup)
- [ ] F16 Client contacts as people (mockup)
- [ ] F29 Documents on companies, clients and positions (mockup)
- [ ] Load deferred companies, contacts and their documents

### Phase 7 — Richer people data
- [ ] F9 Dated career and education (mockup)
- [ ] F10 Richer contact kinds and addresses
- [ ] F11 Workspace custom fields with picklists (mockup)
- [ ] F12 Tag taxonomy and company tags (mockup)
- [ ] F14 Consent, do-not-contact and notice history

### Phase 8 — Positions, pipeline and assessments
- [ ] F19 Position lifecycle and outcome (mockup)
- [ ] F21 Stage history with dates
- [ ] F27 Multiple, free-form and person-level assessments (mockup)
- [ ] F24 Lists not tied to a position (mockup)

### Phase 9 — Correspondence, meetings, tasks and timeline
- [ ] F25 Imported emails and calls
- [ ] F26 Historical meetings and interviews
- [ ] F28 Tasks without a position, and completed task history
- [ ] F30 Imported timeline events

### Phase 10 — Long tail
- [ ] F20 Placements (mockup)
- [ ] F17 Off-limits agreements (mockup)
- [ ] F13 References
- [ ] F31 Bulk invitations for cutover
- [ ] F18 Business development (leads, opportunities)
- [ ] Staging holds no deferred records from any adapter

---

## 2. Source systems: how the data gets out

| Source | Full-fidelity route | What to know |
|---|---|---|
| **Invenias** (Bullhorn for Executive Search) | Azure SQL **BACPAC**, requested by the firm's Systems Administrator in a support session. One backup free, £500 each extra. A *final* backup disables the database and deletes it 25 days later. | Includes document and image binaries. Emails filed from Outlook become **Journal** items. **Categories** tag every record type. **Programmes** are lists and campaigns outside an assignment. Assignment candidates carry firm-defined statuses. A REST API (OAuth 2.0, per-tenant Swagger) exists, but Bullhorn's fair-use policy limits bulk pulls, so it is for delta only. |
| **Bullhorn ATS** | **SQL Server backup** (SQL 2022+ to restore), at most once per 30 days. Standard includes only recent attachments; Full and Final include all of them. | REST API on Growth/Enterprise editions: OAuth → `BhRestToken` + `restUrl`; `/query` (JPQL-like) and `/search` (Lucene); paging by `start`/`count`; `entityFiles` for attachments; event subscriptions for change capture. 700 calls/min (Corporate) to 1,500 (Enterprise). Note bodies are HTML. Custom fields are `customText1..n` whose labels come from `/meta`. |
| **Clockwork** | **REST API v3** (`Authorization: Token …` + `X-API-Key`; firm-wide, no scopes), plus Excel exports. | No documented exit dump. Notes carry @mentions. Scorecards rate candidates against criteria. Statuses plus colour labels. Two-way Gmail/Outlook sync of emails and events. People export caps at 1,000 rows with selectable columns. |
| **Ezekia** | **REST API** (bearer token from an API user), plus Query Builder spreadsheet export. | Firm-defined stages per assignment. Positions (employment) on people. Lists. Several labelled emails per person (Work/Private/Assistant/Other) export in a different order for each person, so parse by label. |
| **Thrive TRM** | **Harvest API v2** (`x-api-key`) for Contact, Company, Search and Candidacy, plus Excel. | Notes, scorecards and documents are not confirmed in the API: ask the vendor for a services export. Thrive 2.0 renamed Search → Project and Assessment → Scorecard; the API keeps the old names. |
| **Spreadsheets** | XLSX/CSV upload, every sheet. | Trackers are messy: one tab per search, stages as free text, notes in cells. Needs interactive mapping and value normalisation. |
| **LinkedIn Recruiter** | Project CSV export (Pipeline / Talent Pool tab). | 25 profiles per export; thin records (name, headline, profile URL, project, stage). Match on the LinkedIn URL. |

**Request the export early.** Vendor dumps take weeks, cost money or only arrive at contract end. Prefer, in order:
SQL backup → full ZIP → API → list CSV. A list CSV silently drops every column that is not on screen.

### How competitors run an inbound migration

| Vendor | What they do |
|---|---|
| Clockwork | Single-cut or **two-cut** (pull twice, check mappings between). 6–10 weeks from data in hand. Completeness and duplicate report before go-live. Publishes a migration worksheet. |
| Ezekia | Their team imports and works through field mapping with the firm, about 4 weeks. The free alternative is CSV import, which they say loses much of the richness. |
| Recruiterflow | Six phases over 6–8 weeks: validate export, joint mapping, extract and transform, **sandbox load**, customer review, final live load. |
| Crelate | Discovery calls, a dedicated migration developer, a **test migration** on real sample data, sign-off before go-live, deduplication across sources. |
| Loxo | Free tier moves people and companies only; full migration (jobs, activities, notes) is a paid service. No deduplication. |
| Vincere | Customer supplies a SQL or CSV backup; changes after the cutoff are billed; the source backup is deleted 30 days after go-live. |

### Practice we adopt

1. Profile first: counts per entity, custom fields, picklists, attachment volume.
2. Mapping workshop: every field, status and stage mapped, unmapped fields decided, mapping signed off.
3. Keep the source id on every record, so re-runs are idempotent and links can be rebuilt.
4. Deduplicate deliberately: strong keys merge, weak signals go to a review queue, nothing merges silently.
5. Attachments are their own pipeline: throttled fetch, retries, checksums, counts.
6. Dry run into a sandbox workspace; the firm reviews sample records, relationships and history.
7. Reconcile: source vs loaded counts per entity, orphans, duplicates. The firm signs it off.
8. Cutover: freeze the source, pull the delta, re-run, go live. Keep the source readable for about 30 days.
9. Engineer for unpublished rate limits: backoff with jitter, checkpoints, per-tenant concurrency caps.
10. Say in writing what does not migrate (automations, reports, saved views).

---

## 3. Canonical entity map

The migration bundle (M1) is built on these canonical entities. "No home" names the gap that gives it one.

| Canonical entity | Invenias | Bullhorn | Clockwork | Ezekia | Thrive | Uncava today |
|---|---|---|---|---|---|---|
| Person | People | Candidate | People | People | People (API: Contact) | `app_lm_person` — founded only via a position (`CandidateService.add`) → **F8** |
| Client contact | People in a company role | ClientContact | People (client) | People | People/Contact | `app_lm_client_representative` holds portal access only → **F16** |
| Company | Companies | ClientCorporation | Companies | Companies | Companies | Per position only (`app_lm_project_triage_company`) → **F15** |
| Client | Company marked client | ClientCorporation | Company (client) | Company (client) | Company | `app_lm_client` |
| Career / education | Positions | CandidateWorkHistory, CandidateEducation | Positions | Positions | — | `app_lm_person.profile` jsonb, free-text periods, max 25 → **F9** |
| Assignment | Assignment | JobOrder | Project | Assignment / Project | Project (API: Search) | `app_lm_project` + `app_lm_position`; no outcome → **F19** |
| Candidacy | Candidate > Assignment | JobSubmission (+Sendout) | Project candidate | Assignment candidate | Candidacy | `app_lm_project_candidate` |
| Stage / status | Configurable statuses | JobSubmission.status | Statuses + colour labels | Firm stages | Project Stages + Statuses | `app_lm_workspace_candidate_stage` / `_status`; no history → **F21** |
| List | Programme, research targets | Tearsheet | Tags / lists | Lists | People Lists | Tags only → **F24** |
| Note | Journal / notes | Note + NoteEntity | Notes (@mentions) | Notes | Notes | `app_lm_person_note`, `app_lm_company_note` |
| Assessment | — | — | Scorecards | Assessments | Scorecards | `app_lm_candidate_scorecard`, one per candidacy → **F27** |
| Document | Documents (in BACPAC) | entityFiles | Attachments | Documents | Documents | `app_lm_person_document*`, people only → **F29** |
| Email / call | Journal (Outlook-filed) | Note / email | Synced mail | Email | Outlook add-in | `app_lm_outreach_message`, needs position + sender user → **F25** |
| Meeting | Actions | Appointment | Calendar events | — | — | `app_lm_person_meeting`, needs a live mailbox → **F26** |
| Task | Actions | Task | Tasks | — | Auto-tasks | `app_lm_task`, needs a position → **F28** |
| Tag / category | Categories | Category, Skill, BusinessSector | Tags | Tags | — | `app_lm_workspace_candidate_tag`, people only, flat → **F12** |
| User | Users | CorporateUser | Users | Users | Users | `app_lm_user` + membership; former staff → **F3** |
| Custom field | — | customText/Int/Date | Custom fields | — | — | `app_lm_project_custom_column`, per position, 4 types → **F11** |
| Placement | — | Placement | — | — | — | **No home → F20** |
| Lead / opportunity | — | Lead, Opportunity | — | Business development | — | **No home → F18** |

---

## 4. Feature-gap catalogue

Priority: **P0** a migration loses data without it · **P1** loses fidelity or usability · **P2** niche.

### Foundation (no screens)

| # | Gap | Uncava today | What to add | Pri | Phase |
|---|---|---|---|---|---|
| F1 | Source ids and provenance | None | A map `(workspace, source_system, source_entity, source_id) → Uncava id`, with the source's created and updated dates and the import time, kept in one table rather than as columns on every migrated row. The author is the F3 placeholder or mapped member. Makes re-runs and delta idempotent. | P0 | 1 |
| F2 | Historical dates | `BaseEntity.created_at` is `@CreationTimestamp`; `PersonActivity.occurredAt` and `PersonDocumentVersion.uploadedAt` are set to now; V185's CHECK forbids `occurred_at` on GENERAL notes | An `ImportContext` that services honour to take a given time. A plain note's date is its backdated `created_at`, so V185's check stays and a GENERAL note with a logged time is refused on every path | P0 | 1 |
| F3 | Authors who never joined | `author_user_id`, `added_by`, `created_by`, `sender_user_id`, `assignee_user_id`, `uploaded_by` are required user FKs | "Former colleague" placeholder users: a new `FORMER_COLLEAGUE` kind in `app_lm_user_kind_chk`, a synthetic non-routable address under `former.uncava.invalid` enforced by a CHECK as V251 does for `SERVICE`, no password, no identity, no membership, never seated. `app_lm_user` is a global identity, so a placeholder never holds the colleague's real address: it would block their later invitation, or bind it to an account carrying another firm's history. Each placeholder belongs to one workspace through its own table, keyed by source system and source user id. The original email is not stored; M4 reads it in memory to match a source user to a current member. Screens show the original name. | P0 | 1 |
| F4 | Side effects of a bulk write | `@[Name](user:…)` mentions notify and email; past-due open tasks feed overdue scans and digests; adds can trigger enrichment | Quiet import mode: no notifications, digests, webhooks or outreach, and no enrichment unless asked; one batch audit event, ids only (Phase 2) | P0 | 1 |
| F5 | Retention erases imports | `NeverContactedErasure` erases a never-notified, never-contacted person on no live position after 6 months | The retention clock for migrated people runs from the import (`app_lm_migration_record.imported_at`), and imported contact history counts as contact; `retention-schedule.md` and `lia.md` say so | P0 | 1 |
| F6 | Rich text and size | Note body max 10,000 chars, outreach `body_text` max 20,000, Markdown only | HTML/RTF → Markdown; overflow kept as an attached original document | P0 | 1 |
| F7 | Duplicate review and merge | `PersonMatcher` (LinkedIn slug; personal email + agreeing name); merge (candidate-crm Phase 4b-2) unbuilt | Review queue for weak signals (phone, name + company) and a real merge | P0 | 5 |

### People

| # | Gap | Uncava today | What to add | Pri | Phase |
|---|---|---|---|---|---|
| F8 | People not on any position | Only `CandidateService.add` founds a person, onto a position | A workspace talent pool: create and keep people with no position | P0 | 5 |
| F9 | Dated career and education | `profile` jsonb: free-text `period`, max 25 entries | Structured start/end, current flag, company id + snapshot, reason for leaving; higher caps | P0 | 7 |
| F10 | Contact kinds and addresses | `app_lm_person_contact`: EMAIL/PHONE × WORK/PERSONAL, max 10 each | Assistant and other kinds, postal addresses, websites and social links, assistant name | P1 | 7 |
| F11 | Custom fields beyond a position | `app_lm_project_custom_column`: per position, TEXT/NUMBER/DATE/BOOLEAN | Workspace field definitions on person, company, client and position, with single- and multi-select | P0 | 7 |
| F12 | Taxonomy | Flat tags on people only | Company tags; hierarchical categories, or a documented flattening rule | P1 | 7 |
| F13 | References | A REFERENCE document category only | Referee records linked to a person | P2 | 10 |
| F14 | Consent history | `app_lm_person_consent*` filled only by Uncava's own request flows | Import lawful basis, consent given/withdrawn with source dates, notice-sent dates, do-not-contact with reason, suppression entries | P0 | 7 |

### Companies and clients

| # | Gap | Uncava today | What to add | Pri | Phase |
|---|---|---|---|---|---|
| F15 | Companies as workspace records | Only per position | A company directory: Apollo id nullable + write-time snapshot (never an FK), notes, documents, tags, people employed there, links to clients and triage rows | P0 | 6 |
| F16 | Client contacts | `app_lm_client_representative`: name, title, email, portal access | Client contacts as people linked to a client, with phones, notes and history; portal access stays an optional extra | P0 | 6 |
| F17 | Off-limits agreements | Per position, Apollo companies only | Client-level agreements with dates and scope, covering non-Apollo companies and individual people | P1 | 10 |
| F18 | Business development | None | Leads and opportunities | P2 | 10 |

### Positions and pipeline

| # | Gap | Uncava today | What to add | Pri | Phase |
|---|---|---|---|---|---|
| F19 | Position outcome | `app_lm_project.archived_at` only | Status (open, on hold, filled, cancelled, lost), close date, fee or retainer terms | P0 | 8 |
| F20 | Placements | None | Placed candidate, start date, package, fee, invoice, guarantee | P1 | 10 |
| F21 | Stage history | `status_changed_at` + timeline lines | A dated stage-event table per candidacy; feeds reports | P0 | 8 |
| F22 | Status mapping | Spreadsheet import ignores status | Map source statuses and rejection reasons onto the workspace catalog, creating missing ones (retired allowed) | P0 | 2 |
| F23 | Client visibility | `client_visible` defaults to true (V132) | Imported candidacies hidden unless the mapping says otherwise | P0 | 2 |
| F24 | Lists | Tags only | Saved lists of people and companies outside a position | P1 | 8 |

### Activity

| # | Gap | Uncava today | What to add | Pri | Phase |
|---|---|---|---|---|---|
| F25 | Email and call history | `app_lm_outreach_message` needs a position, a person and a sender user | Imported messages with no position, original addresses, thread, attachments | P0 | 9 |
| F26 | Meetings and interviews | `app_lm_person_meeting` needs a live mailbox; recordings need a Recall bot | Historical meetings with attendees, date and notes; transcripts as documents | P1 | 9 |
| F27 | Assessments | One `app_lm_candidate_scorecard` per candidacy, against Uncava's criteria | Several assessments per candidacy, free-form source criteria, person-level assessments, linked reports | P0 | 8 |
| F28 | Tasks | `app_lm_task` needs a position, a person and a seated assignee | Tasks on a person, company or client; completed history | P1 | 9 |
| F29 | Documents beyond people | Person documents only; duplicate bytes refused (409); max 50 per person; upload date is now | Documents on companies, clients and positions; import skips duplicates; dated versions; `.msg`/`.eml` | P1 | 6 |
| F30 | Imported timeline events | Fixed `PersonActivityKind`, `occurred_at` now | An imported-event kind carrying the original type and date | P1 | 9 |

### Users

| # | Gap | Uncava today | What to add | Pri | Phase |
|---|---|---|---|---|---|
| F31 | Cutover provisioning | Invitation-only, one at a time | Bulk invitations for active staff at go-live; former staff map to F3 placeholders. Nobody joins without an invite. | P1 | 10 |

### The migration engine

| # | Piece | What it is | Phase |
|---|---|---|---|
| M1 | Migration bundle | A versioned JSON-lines bundle of the canonical entities in §3, plus attachments with checksums. Every adapter emits it. | 1 |
| M2 | Adapters | A separate extractor CLI module, outside the API, so SQL Server drivers and vendor credentials never enter the app. | 3, 4 |
| M3 | Staging | Per-workspace staging tables with forced RLS (`TenantTableGuard`), work in `WorkspaceScope`, workspaces found through a V189-style resolver. Records with no home yet stay deferred. | 2 |
| M4 | Mapping | Per-migration field, status, user, tag and custom-field mapping, with value normalisation. Reuses `HeuristicColumnMatcher` and `ColumnMappingProposer`. | 2 |
| M5 | Loader | Writes through the feature services in an `ImportContext`, one transaction per record, resumable and idempotent through F1. Worker modelled on `ImportEnrichmentWorker`. Runs as the migration's own service account and enters the target workspace as a job does (see *Who writes into a customer's workspace* below). | 2 |
| M6 | Dry run and reconcile | Load into a sandbox workspace; counts per entity, orphans, duplicates, sample review; sign-off recorded. | 2 |
| M7 | Delta and cutover | Freeze the source, pull what changed since the full load, re-run, go live. | 4 |
| M8 | Console | Screens under the platform console; API at `/api/v1/platform/migrations/**` behind `@RequirePlatformPermission` and, for upload, load and go-live, `@RequireRecentTwoFactor`. A load into a live workspace needs that workspace's admin consent first. | 2 |
| M9 | Compliance | New tables in the retention schedule and subject-access export (coverage tests fail otherwise); staging and customer dumps purged on a schedule; logs masked; DPA note for holding a customer's dump. | 2 |

### Who writes into a customer's workspace

A platform role sits above every tenant and inside none, so the operator never becomes a member of the workspace a
migration loads into, and `SUPER_ADMIN` never reaches a tenant route.

- **The principal.** Each migration gets its own service account: a V251 `SERVICE` user named after the migration,
  with no password, no identity and no membership. Every row the loader writes that names a writer names this account,
  or the F3 placeholder or mapped member who wrote the original. The operator's id is on the console's audit trail,
  never on tenant rows.
- **The scope.** The loader is a worker, not a request. It opens `WorkspaceScope.run(targetWorkspaceId, …)` before
  each record's transaction, as every job with no principal does, and calls the feature services' own methods, which
  take the actor explicitly. The `@Require*Permission` guards sit on the tenant controllers, which the loader never
  calls, so nobody's role is widened to make a load work. The target workspace is read off the migration row, never
  off a request parameter.
- **Consent.** A sandbox workspace is created by the migration and holds only its data. A load into a customer's
  live workspace (go-live, delta) needs one of its admins to grant it first, in their own workspace settings; the
  grant names the migration, expires, and can be withdrawn.
- **Audit the customer can see.** Each run writes one batch event to the target workspace's audit log, with counts
  and ids only, which its admins read like any other event. The console keeps its own platform audit of who
  uploaded, mapped, ran and signed off.

---

## 5. Open questions

- Who pays for Invenias' extra backups, and how long vendors take to deliver an export.
- How long a sandbox workspace is kept after go-live.
- Whether email history synced from personal mailboxes is in scope, firm by firm.
- Whether deferred staging may outlive a 30-day post-go-live window while its home phase is still unbuilt.

---

## Appendix: sources

Vendor pages read through search summaries in November 2026; confirm endpoints against the live API reference before building an adapter.

- Invenias: [requesting a backup](https://kb.bullhorn.com/invenias/Content/Invenias/Topics/requestingABackupOfInvenias.html) · [actions and journal](https://kb.bullhorn.com/invenias/Content/Invenias/Topics/actionsAndJournal.html) · [categories](https://kb.bullhorn.com/invenias/Content/Invenias/Topics/categoriesEssentialsWebApp.html) · [programmes](https://kb.bullhorn.com/invenias/Content/Invenias/Topics/programmeRecordOverview.html) · [API docs](https://bullhorn.github.io/invenias-api-docs) · [API fair use](https://bullhorn.github.io/api-fair-use-policy)
- Bullhorn: [REST API docs](https://bullhorn.github.io/rest-api-docs) · [requesting a data backup](https://kb.bullhorn.com/ats/Content/BHATS/Topics/requestingDataBackup.htm) · [API usage limits](https://kb.bullhorn.com/ats/Content/BHATS/Topics/understandingBHAPIUsageLimitsVersioningBackwardCompatibility.htm) · [event subscriptions](https://bullhorn.github.io/REST-API-Event-Subscriptions/)
- Clockwork: [feature guide](https://www.clockworkrecruiting.com/hubfs/Clockwork%20Complete%20Feature%20Guide.pdf) · [people export](https://support.clockworkrecruiting.com/article/1115-people-export) · [migration best practices](https://www.clockworkrecruiting.com/blog/data-migration-best-practices-when-switching-your-search-firms-software) · [migration worksheet](https://www.clockworkrecruiting.com/hubfs/V2%20Data%20Migration%20Worksheet.pdf)
- Ezekia: [API integration](https://ezekia.freshdesk.com/support/solutions/articles/101000510621-api-integration) · [export](https://ezekia.freshdesk.com/support/solutions/articles/101000566211) · [moving to Ezekia](https://ezekia.freshdesk.com/support/solutions/articles/101000400047-what-is-the-process-to-move-to-ezekia-from-another-platform-)
- Thrive TRM: [API v2](https://api.services.thrivetrm.com/api/docs/v2) · [glossary](https://intercom.help/thrive2/en/articles/11900201-thrive-2-0-glossary) · [scorecards](https://intercom.help/thrive2/en/articles/10446950-scorecards)
- LinkedIn Recruiter: [export profiles](https://www.linkedin.com/help/recruiter/answer/a412149)
- Inbound migration practice: [Recruiterflow](https://recruiterflow.com/blog/recruiterflow-migration/) · [Crelate](https://www.crelate.com/ats-data-migrations) · [Loxo](https://help.loxo.co/en/articles/3213177-data-migration-checklist) · [Vincere terms](https://www.vincere.io/terms-of-service-data-migration/) · [Dillistone](https://www.dillistone.com/insights/data-migration-to-new-executive-search-software/)
