# Migration bundle, version 1

The one format every source adapter writes and the loader reads (M1 in [data-migration.md](data-migration.md)).
Each extractor turns a source system's data into a bundle, so the loader only ever reads this format, whatever the
source.

The schema is [`apps/api/src/main/resources/migration/bundle-v1.schema.json`](../apps/api/src/main/resources/migration/bundle-v1.schema.json).
`BundleValidator` (`migration/service`) applies that file itself, so the schema is the only definition. Change the
schema and the validator follows.

## Layout

A bundle is one zip:

```
manifest.json            what the bundle is, where it came from, and one entry per entity file
<entity>.jsonl           one record per line, UTF-8, for each entity present
attachments/<sha256>     every file a record names, stored under the hex SHA-256 of its bytes
```

```json
{
  "format": "uncava-migration-bundle",
  "version": 1,
  "source": { "system": "BULLHORN", "exported_at": "2026-11-01T09:00:00Z", "label": "Acme full backup" },
  "files": {
    "person": { "path": "person.jsonl", "count": 18233 },
    "note":   { "path": "note.jsonl",   "count": 402117 }
  }
}
```

`source.system` is one of `INVENIAS`, `BULLHORN`, `CLOCKWORK`, `EZEKIA`, `THRIVE`, `SPREADSHEET` or
`LINKEDIN_RECRUITER`. An entity the source has nothing for is left out of `files`.

## Records

Every record has:

| Field | Meaning |
|---|---|
| `id` | The record's id in the source, 1–200 characters, unique within its entity. With the source system, it is the key of `app_lm_migration_record` (F1), so a second load of the same bundle, or a delta, finds the row it wrote last time. |
| `created_at`, `updated_at` | When the source says it was created and last changed. |
| `created_by` | The source user who created it. |
| `extra` | Every source field with no field of its own here, keyed by its source name. **Nothing is dropped.** A field the schema does not name is refused, so an adapter puts it in `extra` rather than losing it. |

A field ending `_id` (or `_ids`) holds the source id of another record. The schema marks it `x-ref: <entity>`. A
polymorphic owner (`document.owner_id`, `tagging.target_id`, `custom_value.target_id`) is marked `x-ref-by`, which
names the field holding its entity. Every reference must resolve to a record in the bundle.

The 27 entities are the canonical entities of [data-migration.md §3](data-migration.md#3-canonical-entity-map):
`user`, `company`, `person`, `person_contact`, `person_career`, `client`, `client_contact`, `position`, `candidacy`,
`stage_event`, `note`, `assessment`, `document`, `task`, `email`, `meeting`, `list`, `list_member`, `tag`, `tagging`,
`custom_field`, `custom_value`, `placement`, `consent`, `reference`, `off_limits`, `lead`. The schema has each one's
fields. A bundle carries all of them from Phase 2 on, even where Uncava has no home yet; those records wait in
staging as deferred.

Rules worth knowing:

- **Times carry their offset** (`2019-03-04T10:15:00+04:00`). The extractor converts a source's local times, since
  only it knows the source's zone. Dates are `YYYY-MM-DD`.
- **Bodies keep their source format.** `body_format` is `PLAIN`, `HTML` or `RTF`, and the loader converts them
  (`ImportedText`, F6). An adapter never strips HTML itself.
- **Files are content-addressed.** A `file` is `{sha256, file_name, media_type, size}`, and its bytes are at
  `attachments/<sha256>`. Two records naming the same file share one entry.
- **Users are records too.** Every author, owner and assignee is a `user`. Mapping matches each one to a member or
  makes a former-colleague placeholder (F3). A user's `email` is read only while mapping and is never stored.

## Validation

`BundleValidator.validate` reads the zip in place, from a file or from any seekable channel (the console reads an
uploaded bundle where it is stored, [migration-console.md](migration-console.md)), extracts nothing, and returns a
`BundleReport`: the record
count of each entity, the first 500 problems, and how many there were in all. A problem names the file, line, record
id, field and a `BundleProblemCode`, **never the value**, because bundles hold personal data and a report is shown and
logged. It checks:

- the manifest's shape, entity names and counts, and that every named file exists;
- every line is JSON and every record matches its entity: required, unknown and mistyped fields, enum values, lengths,
  date formats;
- ids are unique within an entity, and every reference resolves (a second pass, so memory holds ids rather than
  references);
- every attachment is present, with the size and SHA-256 its records state, read no further than that size, so a highly
  compressed entry is never inflated in full;
- paths that are absolute or climb out (`..`), and any name the zip holds twice, are refused;
- a manifest is at most 1 MB and a record line at most 4 MB.

The schema may use only the keywords and formats `BundleSchema` applies; any other fails the load, so a rule the
validator would not enforce can never sit in the schema looking enforced.

A bundle is loaded only once its report has no problems.

## Versioning

`version` is 1. A change that an old loader would misread (a renamed or retyped field, a new required field) is a new
version with its own schema file. A new optional field or a new entity is added to version 1, because an old bundle
still validates against it.
