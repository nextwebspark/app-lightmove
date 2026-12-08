# Candidate documents

A person's CV, cover letter, references and the like, kept on the workspace **person** (never on one
mandate), versioned, and recorded on the timeline. File handling only: parsing a CV into the profile is
a later phase.

| Phase | State |
|---|---|
| 0 — Mockups: the Documents tab, upload tray, CV chip, preview, timeline chip | **Drawn** (`Candidates.dc.html`, the executive drawer in `Position.dc.html`) |
| 1 — V105, `core/storage`, `PersonDocumentService`, routes, bucket | **Built** |
| 2 — SPA, built from the approved mockup | **Built** (`apps/web/src/features/candidates/components/documents`) |
| 3 — Download as PDF, through our own converter (confidential report, step 2) | **Built** (`core/pdf`, `ops/pdf-converter`; "PDF download" below) |
| Later | Virus scanning · DOCX→PDF *preview* in the sheet · caching a converted PDF · CV parsing · share a document with a client seat · documents in merge · GDPR erasure · retention · orphan sweep |

## How established systems do it

- **The file belongs to the person.** Ashby, Greenhouse and Invenias keep documents on the candidate, not
  on the application. Ashby shows the latest resume everywhere and adds "See latest resume" where an
  application holds an older one.
- **Every document has a type.** Greenhouse requires resume / cover letter / offer / take-home / other.
  SmartRecruiters and Bullhorn use similar lists.
- **A new CV is added, not overwritten.** Bullhorn keeps every one in a Files tab. Invenias marks one as
  the **Default CV**, which is also the only one search reads. SmartRecruiters refuses an exact
  duplicate.
- **Formats and size.** The usual set is PDF / DOC / DOCX / RTF / TXT / ODT plus images for scans, with a
  cap of 5–100 MB (20 MB is common).
- **Storage.** Files sit in private object storage behind short-lived access. Virus scanning runs
  asynchronously and warns on download (Greenhouse, Ashby).
- **Visibility.** Documents can be private, and clients see only what a recruiter chooses to share
  (Loxo's submit flow, Teamtailor's anonymised CV).

## Decisions

- **Model.** A **document** is the card (category, title, CV mark), and its **versions** are the files.
  There is at most one **primary CV** per person, enforced by a partial unique index. The first CV takes
  the mark, and when the primary CV is removed the next one takes it.
- **Same name means next version.** A file whose name matches (case-insensitively) the latest version
  of a document on the person becomes that document's next version, unless the upload says
  `asNewDocument`. "Upload new version" on a card adds a file under any name.
- **Duplicate bytes are refused.** The same bytes (SHA-256) already on the person answer
  `409 PERSON_DOCUMENT_DUPLICATE` with `duplicateOf: {documentId, versionNo}`.
- **The file is judged by its bytes.** Name and signature must agree on one of PDF, DOCX, ODT, DOC, RTF,
  TXT, PNG or JPEG (`DocumentFormat`). Whatever content type the browser declares decides nothing.
- **Staff only**, like notes (D1).
  - **Routes:** the position's (`WORK_EXECUTE`) and the workspace's (`CANDIDATE_POOL_MANAGE`). A client
    seat reaches neither.
  - **Removing** a document is for whoever filed it, and a version for whoever uploaded it; a holder of
    `WORKSPACE_MANAGE` can remove either (`PERSON_DOCUMENT_NOT_YOURS`).
  - **Editing:** any staff member may rename a document, change its category or move the CV mark.
- **Storage.** The bytes live in a private GCS bucket (`DocumentStore`, `lightmove.storage.*`), never in
  Cloud SQL.
  - **Upload:** the file is checked, hashed and written before any row exists. If the rows then fail, the
    object is deleted.
  - **Removal:** the rows go first and the objects after. A crash leaves an unreferenced object, never a
    row pointing at nothing.
  - **Download:** the API streams every file itself, so there are no signed URLs. The SPA and the API
    stay one origin, and every download is audited (`PERSON_DOCUMENT_DOWNLOADED`).
  - **What a download is served as:** a PDF or image asked for as a preview goes out `inline` as its own
    type. Everything else is an `octet-stream` attachment. All of it is `nosniff` and `no-store`.
  - **As a PDF** (`?format=pdf`): see "PDF download" below.
- **Timeline.** Four kinds: `DOCUMENT_ADDED`, `DOCUMENT_VERSION_ADDED`, `DOCUMENT_VERSION_REMOVED` and
  `DOCUMENT_REMOVED`, under a `documents` group.
  - A line carries only the document id, version and category.
  - The read adds the document's current title as `details.document` while the document exists, so a
    removed one leaves no name behind (the note excerpt's rule).
- **Limits** (`lightmove.person-documents.*`): 20 MB a file, 50 documents a person, 20 versions a
  document (`PERSON_DOCUMENT_LIMIT`).
- **Made by Uncava.** A confidential report (`docs/confidential-reports.md`) is filed through
  `PersonDocumentService.fileGenerated`: category `CONFIDENTIAL_REPORT`, titled "Confidential report · {position}",
  the next version of its document while that document is on the person. It is audited and timelined as an upload,
  and never refused as a duplicate. It is never read back into a model's material (`CandidateMaterialService`).
  A document in that category keeps it (`PATCH` with another `category` is `VALIDATION_FAILED`, and the card offers
  no other): it holds the package and the scores, and moved to CV it would be read, attached and stacked on as one.
  Nothing else enters it: an upload naming it, or a `PATCH` to it, is `VALIDATION_FAILED` on `category`, and no
  picker offers it, since a file moved in by a slip could never be moved back.

## API

Under `/api/v1/projects/{projectId}/candidates/{candidateId}/documents` (`WORK_EXECUTE`) and
`/api/v1/candidates/{personId}/documents` (`CANDIDATE_POOL_MANAGE`):

| Method | Path | What |
|---|---|---|
| `GET` | (base) | Cards, primary CV first, then by category, then latest upload. Each carries its versions, newest first, with `previewable`, `pdfConvertible` and `removable` |
| `POST` | (base) | Multipart `file`, optional `category` (`cv`, `cover_letter`, `reference`, `certificate`, `assessment`, `other`; never `confidential_report`, which only Uncava files; guessed from the name when absent), `asNewDocument`. Answers `{outcome: created \| new_version, document}` |
| `POST` | `/{documentId}/versions` | Multipart `file` |
| `PATCH` | `/{documentId}` | `{title?, category?, primaryCv?}` |
| `DELETE` | `/{documentId}` | The whole document |
| `DELETE` | `/{documentId}/versions/{versionId}` | One file; removing the last one removes the document |
| `GET` | `/{documentId}/versions/{versionId}/content?preview=` | The file |
| `GET` | `/{documentId}/versions/{versionId}/content?format=pdf` | The file as a PDF: a Word, ODT or RTF version converted, a PDF as it is (always an attachment; `preview` is ignored) |

## PDF download

A Word, ODT or RTF file downloads as a PDF from the first item of its card's ⋯ menu, **Download as PDF**
(`Position.dc.html`'s document row; both person drawers draw the same card). It is step 2 of the confidential
report, whose later PRs render reports and convert their attachments through the same seam.

- **The converter is our own service.** `core/pdf`'s `PdfConverter` takes a stream and its `DocumentFormat` and
  answers PDF bytes. `GotenbergPdfConverter` streams one `files` part named `source.<format>` (never the person's
  file name) to Gotenberg's `/forms/libreoffice/convert`, with the request's correlation id as `Gotenberg-Trace`
  and, on Cloud Run, a Google ID token for `lightmove.pdf-converter.audience` from the application default
  credentials. It is not a paid vendor, so no `VendorClientFactory` permit and no retry. With no
  `lightmove.pdf-converter.url` the bean is `UnconfiguredPdfConverter`, which converts nothing rather than crashing;
  an audience the credentials cannot mint a token for fails the boot. The service itself: README, "The PDF converter".
- **Which files.** The converter says, and `pdfConvertible` on each version repeats it (`PdfConverter.converts`):
  DOCX, DOC, ODT and RTF through Gotenberg, nothing where no converter is configured, so the menu never offers a PDF
  it cannot make. A PDF asked for as a PDF is streamed as it is, with nothing converted; any other format is refused.
- **Same doors, same audit.** The route is the content route of both doors, so a client seat reaches neither
  (`WORK_EXECUTE` / `CANDIDATE_POOL_MANAGE`). Every download, PDF or not, records `PERSON_DOCUMENT_DOWNLOADED`
  with `format` (`original` or `pdf`) beside `preview`, and the audit log reads "Downloaded a candidate's document
  as a PDF". A conversion that fails records nothing, since nothing left the app. A document that left inside a
  confidential report's PDF (`docs/confidential-reports.md`, "Attachments") records the same on its own trail, with
  `carriedBy` the report's document (`PersonDocumentService.recordCarriedInPdf`).
- **Budget.** Each conversion runs LibreOffice, so `RateLimitGuard.checkDocumentPdfConversion` allows 60 an hour
  per person and 600 per IP (`lightmove.auth.rate-limit.document-pdf-conversions-per-hour[-per-ip]`); a PDF served
  as it is spends none.
- **Nothing kept, little held.** The PDF is built for the response and dropped: no storage write, no cache (a
  later item). The converter call holds no transaction. The source streams from storage to the converter, never
  whole in memory, and is already bounded at upload (`lightmove.person-documents.max-file-size-bytes`, 20 MB; the converter's own
  `--api-body-limit=32MB` refuses more). The answer is held until it is checked, capped at `max-output-size` (30 MB,
  under Cloud Run's 32 MiB response cap) and read no further; one API instance runs at most
  `max-concurrent-conversions` (4) at once, so conversions hold at most about 120 MB there, and a fifth waits up to
  `connect-timeout` for a turn before it is refused as unavailable. A Gotenberg 400 is logged at WARN with its trace,
  since a form this client sends wrong would otherwise read as every file being damaged.
- **Refusals** (`ErrorCode`, worded in `errorCodes.ts`):

  | Code | Status | When | On screen |
  |---|---|---|---|
  | `DOCUMENT_PDF_UNAVAILABLE` | 503 | it timed out, could not be reached, answered 5xx, 401/403/404 or 429, or sent back something that is not a PDF; or this instance's conversions were all busy | "The PDF couldn't be made just now. Try again in a moment, or download the original." |
  | `DOCUMENT_PDF_NOT_CONVERTIBLE` | 422 | Gotenberg refused the file itself (400, 413: password-protected, damaged, too large), or the PDF is over its cap | "This file couldn't be turned into a PDF. It may be password-protected or damaged. Download the original instead." |
  | `DOCUMENT_PDF_FORMAT_UNSUPPORTED` | 400 | the version is not a PDF, nor a format the converter converts (none, where no converter is configured) | "Only Word, ODT and RTF documents can be downloaded as a PDF." |

- **Settings** (`lightmove.pdf-converter.*`, `PdfConverterSettings`): `url`, `audience`, `connect-timeout` (5s),
  `read-timeout` (60s, above the image's `--api-timeout=45s`), `max-output-size` (30MB),
  `max-concurrent-conversions` (4). Locally
  `ops/dev/api.sh` sets the URL to `http://127.0.0.1:55434` and no audience.

## UI brief for the mockup (Phase 0)

The pattern Bullhorn and Ashby use, laid onto the drawers we already have:

1. **Workspace person drawer** (`Candidates.dc.html`). The tabs become **Profile · Notes · Documents
   (count) · Timeline**.
2. **Both person drawers** (a position's executive, the workspace's person). A **Documents** tab after Notes, staff
   only; a file dragged over any tab of the record opens it.
3. **CV one click away.** The drawer header carries a **CV · v3 · 12 Mar** chip for the primary CV,
   with Preview and Download. Opening the CV is the most common act, so it is not buried in a tab.
4. **The Documents tab:**
   - **Drop and upload.** The whole tab is a drop target, and there is an **Upload** button. Several
     files can go at once.
   - **Upload tray.** One row per file, showing:
     - a category picker, pre-filled with the guess from the file name;
     - what the file will become: *"New version of Jane_CV.pdf (v2 → v3)"* with a **Keep as a separate
       document** switch, *"New document"*, or *"Already uploaded as Cover letter v1"* (greyed out; the
       server's 409 confirms it).

     One **Upload n files** button sends them all.
   - **Cards, grouped by category, CV first.** Each card shows a type icon, the title, a category chip,
     a ★ on the primary CV, `v3`, the size, and who uploaded it and when.
   - **Card actions:** Preview (PDF and images), Download, **Upload new version**, and ⋯ (Download as PDF
     for a Word, ODT or RTF file, then Rename, Change category, Make primary CV, Delete).
   - **Version history** expands inline: each version with Download, and Delete for its uploader or an
     admin.
5. **Preview** opens in a wide side sheet. The file is fetched as a blob and shown in a sandboxed
   `<iframe>` (PDF) or an `<img>`. DOC and DOCX download, as they are or as a PDF; previewing one is later.
6. **Timeline.** A **Documents** chip, with lines that read *uploaded a CV — Jane Doe CV*, *uploaded
   version 3 of the CV*, *deleted a reference*. `candidateActivity.ts` already phrases these.

The mockup states to draw are: the tab empty, loaded, and with version history open; the tray in all
three outcomes; the CV chip; the preview sheet; and the timeline chip. All in the UNCAVA palette.

## Operations

- **Bucket.** `ops/gcp/bootstrap.sh` creates `${GCP_PROJECT}-lightmove-documents` and enables the
  Storage API.
  - Uniform access, public access prevention enforced, no object versioning.
  - The runtime service account gets `roles/storage.objectUser` on that bucket only.
- **Deploys.** Both `deploy.yml` and `ops/gcp/deploy.sh` set `STORAGE_PROVIDER=gcs` and
  `STORAGE_BUCKET`. `vars.DOCUMENTS_BUCKET` overrides the name.
- **Local and tests.** `npm run dev` and the tests use the filesystem store: `.data/documents`
  (gitignored) and `target/test-documents` respectively.
- **The PDF converter.** `npm run dev` runs it on `localhost:55434` (`ops/dev/pdf-converter.sh`); deployments get
  the private `pdf-converter` Cloud Run service (README, "The PDF converter"). The integration tests use
  `RecordingPdfConverter`; `GotenbergPdfConverterTest` holds the HTTP contract against a JDK `HttpServer`, and
  `GotenbergPdfConverterContainerTest` (tag `pdf-converter`, off by default) builds the real image and checks the
  fonts are embedded, and that a document's linked image, `INCLUDEPICTURE` / `INCLUDETEXT` field or ODT section
  link is never fetched — over HTTP to a listener the container can reach, or from its own disk.
