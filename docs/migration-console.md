# The migration console

Platform → Migrations: how Uncava's staff bring a firm's data in from another system (`docs/data-migration.md`
Phase 2). The mockups are `uncava-design/Platform.dc.html` (`section=migrations`) and `PlatformMigrations.dc.html`.
Who may use it, and the console's rules, are [platform-console.md](platform-console.md). The format every source is
turned into is [migration-bundle.md](migration-bundle.md).

A migration runs **Upload → Check → Map → Dry run → Customer review → Go live**. Phase 2 ships it in four parts:

| Part | Steps | Status |
|---|---|---|
| 1 | New migration, Upload, Check, staging | This doc |
| 2a | Map: fields, stages, people, tags | This doc |
| 2b | Workbooks and LinkedIn Recruiter exports | Not started |
| 3 | Dry run into the sandbox, the reconcile report, the firm's review and sign-off | Not started |
| 4 | The firm's permission, and the load into its live workspace | Not started |

A later step shows on the stepper but cannot be opened until its part ships.

## Nobody from Uncava joins the firm

- **A migration is console data** (`app_lm_migration`, V266): ids, a label, the export's name and size, the check's
  counts and problem codes. It carries no `workspace_id`; it names the firm's workspace.
- **It has its own account.** Creating a migration makes a `SERVICE` user named "Uncava migration M-0012", with no
  password, no sign-in and no membership (`User.serviceAccountForMigration`). Rows the load writes name it, or the
  source's own author; never the operator.
- **It founds a sandbox** (`SandboxWorkspaces.foundFor`): a workspace named "<firm> (sandbox)", with the firm's
  domain, mode and company, `sandbox_for` set to the firm's, founded by that account. No member, no trial and no
  subscription, so it draws no credits and is refused nothing. The firm's reviewers are invited into it in part 3.
  Nobody from Uncava is ever a member of it, or of the firm's workspace.
- The operator's id is on the platform audit trail (`MIGRATION_CREATED`, `MIGRATION_BUNDLE_UPLOADED`), never on a
  tenant row.

## Upload, in parts

Cloud Run takes no request over 32 MiB, and an export can be 2 GB, so the browser sends it in parts:

1. `POST /api/v1/platform/migrations/{id}/uploads` with the file's name and size, which needs a fresh two-factor code.
   It answers an `uploadId`, the part size (8 MiB) and how many parts to send. It throws away the last upload, its
   parts and anything it staged, and is refused while a check is running.
2. `PUT …/uploads/{uploadId}/parts/{n}`, the raw bytes. Every part but the last is exactly 8 MiB. Each PUT is stored
   under a key of its own, `ws/{firm}/migrations/{id}/bundle/{uploadId}/{n}-{random}`, under the firm's documents so
   its purge takes it, and then recorded in `app_lm_migration_part` under the migration's row lock. A part sent again
   replaces the one recorded before it, whose object is then deleted.
3. `POST …/uploads/{uploadId}/finish` checks that every part arrived at its size, queues the check and wakes the
   worker once it commits.

A part of an upload already finished or replaced is refused and its object deleted, so the bytes a check reads never
change under it, and two operators, or a retry arriving late, never mix two files. Start and every part are refused
once the firm's workspace is deleted (`MIGRATION_FIRM_NOT_ELIGIBLE`).

## Check

`MigrationCheckWorker` claims the oldest queued bundle and runs `MigrationBundleCheck` on a thread of its own
(`ClaimedJobDrainer`, as the eval runs use), never on the scheduler's shared threads: a check takes minutes. A finish
wakes it after commit, and `lightmove.migration.check-tick` looks again in case a wake was missed. It reads the
recorded part keys once, when it claims:

1. **Read where it is stored.** `StoredBundleChannel` reads the parts as one seekable file, one part in memory at a
   time, so a 2 GB bundle is checked on a 1 GiB instance. The zip reader is commons-compress's, which takes a channel.
2. **SHA-256** of the whole file, kept on the migration.
3. **`BundleValidator`**, as in [migration-bundle.md](migration-bundle.md). Attachments are read in the order the zip
   stores them, so no part is fetched twice.
4. **Staging (M3).** A bundle with no problems has every record written to `app_lm_migration_staged_record` under the
   firm's workspace, in its `WorkspaceScope`, 500 to a transaction, replacing whatever an earlier attempt staged. Each
   row holds the record as JSON, its entity, source id and line, and waits as `PENDING`. Every staging transaction
   first holds the firm's row `FOR SHARE` and checks it is still live, so a deletion or the purge waits for the batch
   rather than people's records landing in a workspace on its way out; a firm gone ends the check `FAILED`.

The check touches its claim with every part it reads and in every staging transaction, and each touch and its finish
name the attempt and the upload it claimed: a check whose claim another instance took, or whose upload was replaced,
stops at its next touch and writes nothing. A NUL character in a record, which JSON allows and Postgres's jsonb
refuses, is dropped as the record is staged. A check that stops touching it for `check-stale-after` (15 minutes) is taken
again by another instance, and one taken three times is given up as `FAILED`. A bundle with problems is `PROBLEMS`:
the page shows the first 500 by file, line, record id, field and code, never a value, and nothing is staged.

## Map

Once the check has passed, the Map step (`MigrationMappingService`, `GET`/`PUT /api/v1/platform/migrations/{id}/mapping`)
gives every source value an answer before the dry run loads anything. Its rows come from staging, read in the firm's
scope; its choices from the firm's own catalogue (`FirmMappingCatalogue`): its live statuses and the reasons for
leaving each offers, its active staff, its live tags. Reading the pipeline seeds the firm's default one if it has none,
as the firm's own first look would. Answers are kept in `app_lm_migration_mapping` (V267), keyed by the source value, so
a new upload of a corrected export keeps them.

| Tab | One row per | Comes in as | Proposed |
|---|---|---|---|
| Fields | key people's `extra` holds, with up to 3 samples (an address or phone shortened) | a person field, or kept in the record only | the spreadsheet import's header matcher, when certain; else kept |
| Stages | candidacy status (its stage where it has none), with how many | a live status, and a reason for leaving when the status offers any | the status with the same label |
| People | source user, with their notes and tasks | a member, a former colleague (F3), or nobody named (the migration's own account) | the member with the same address ("Matched by email"); else a former colleague |
| Tags | source tag, with the people given it | one of the firm's tags, a new one, or none | the tag with the same label; else a new one |

A proposal is kept until an operator answers, and follows the firm's catalogue until then: a colleague who has since
joined, or a tag since made, is proposed on the next look. An operator's answer is never replaced. A field key longer
than 300 characters, or blank, is not listed, and only the first 200 keys are (the rest are counted); like any field
kept in the record, they travel with it. A tag given to no person waits for its home with companies and positions
(Phase 6) and is not listed.

A status or user with no answer, a status that offers reasons with none chosen, or an answer the firm no longer offers
is left, and **the dry run waits on what is left**. A choice is checked against the firm's catalogue before it is kept,
and audited `MIGRATION_MAPPING_CHANGED` with its keys. A source user's address is read from staging to match and to
show, and is never written anywhere. A person custom field has no home yet (F11), so the mockup's "New custom field" is
not offered; a field kept in the record travels with it.

## Data held

The export and its staged records are the firm's people's data, held for the firm as its processor. Both are under
the firm's workspace: the parts in its documents, the records under forced RLS. A new upload deletes both, and the
firm's purge takes both (`docs/gdpr/retention-schedule.md`). Deleting them 30 days after go-live ships with part 4.

Staged records name no person yet, so a subject access request does not reach them: they are a copy of the source
system's, which the firm still holds and answers from until go-live. Once loaded, the person's own rows are exported.

**The sandbox goes with the firm.** Workspaces are tombstoned, never deleted, so no `ON DELETE CASCADE` on
`sandbox_for` or `firm_workspace_id` ever fires. `SandboxWorkspacePurge` does it instead: when the firm's purge begins,
each of its sandboxes is deleted with nothing to wait for, and the next purge pass takes it. At the purge, not the
deletion, so a firm restored in its grace period keeps its sandbox.

## Not built yet

- Workbooks and LinkedIn Recruiter exports (part 2). Upload takes a bundle `.zip` only.
- Creating a missing status from the Map step (F22): an operator picks one of the firm's.
- The dry run, the review, permission and go-live (parts 3 and 4).
- Deleting the export and its staging 30 days after go-live (part 4). It must ship before a real firm's export is
  uploaded; until then a new upload or the firm's purge is what deletes them.
- The migration's own service account outlives the migration: no membership and no sign-in, but its row stays.
- What happens to a sandbox once its migration is live, and when it is deleted before the firm is
  (`docs/data-migration.md`, Open questions).
