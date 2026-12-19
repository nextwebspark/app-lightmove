# Confidential reports

A confidential report is the document a firm sends its client about one shortlisted candidate. It is laid out in a
Word template, either the firm's own or the built-in **Standard**. A researcher creates one from the candidate's
Assessment tab, it is filed in their Documents, and it downloads as Word or PDF. The mockups are in `uncava-design`:
`ConfidentialReportStandard.dc.html` (the document), `SettingsReportTemplates*.dc.html` (Settings) and
`PositionConfidentialReport.dc.html` (create and review).

| Step | What | State |
|---|---|---|
| 1 | Expected package, mobility and availability on the record (`MoveExpectations`, V249) | Built |
| 2 | The PDF converter, and Download as PDF for any Word document (`core/pdf`; `candidate-documents.md`) | Built |
| 3.1 | The Standard template, the Word renderer, Standard's branding in Settings (V272) | Built |
| 3.2a | Creating a report: the draft and its sources, the AI's two reads, Create into Documents (V273) | Built |
| 3.2b | The create dialog, the review panel and the Assessment card | **Built** |
| 3.3 | Documents attached at the end of the PDF (V274) | **Built** |
| 3.4 | The review's Preview PDF, and drafts that expire after 30 days unchanged (V275) | **Built** |
| 4.1a | Uploaded templates: upload, clean, read once by AI and tagged, confirmed on the review API, published (V276) | **Built** |
| 4.1b | The Settings list, upload dialog and field review page for uploaded templates | **Built** |
| 4.2a | Creating a report in an uploaded template: the parts it asks the AI for, rating levels, "Not disclosed" (V277) | **Built** |
| 4.2b | The template picker in the create dialog, its written parts on the review panel, "Create from another template" | **Built** |

## The Word renderer (`core/docx`)

`DocxTemplateRenderer.render(template, TemplateFields, DocxProperties)` fills a `.docx`'s tags and rewrites its
properties. It works on the package's own XML (`DocxPackage`, read within `DocxFormatReader`'s bounds: 1,000 parts,
64 MB unpacked, and no one part past 16 MB or named twice however it is cased; parsed with no DTD, external entity or
XInclude, and no deeper than 300 elements), so styles, numbering, shapes and fields such as page numbers come through
untouched. A section opened again inside its own section is refused, and one part copies at most 200,000 elements
however its sections nest: a stranger's template cannot multiply itself without end. poi-tl was rejected in the
spike: it cannot repeat a block spanning several table rows.

**Tags.** Mustache's, in the text of the body, headers, footers and text boxes (both copies of a text box: Word's
`mc:Choice` and its `mc:Fallback`):

| Tag | Does |
|---|---|
| `{{path}}` | the value as text. Line breaks become `w:br`; characters XML 1.0 cannot hold are dropped. A path the values lack prints nothing and is reported in `DocxRendering.unresolvedPaths` |
| `{{#path}}…{{/path}}` | once per item of a list, once for a value that is there, never for one that is not (blank text, a false flag, an empty list) |
| `{{^path}}…{{/path}}` | only where the value is not there |
| `{{@path}}` | the picture in the same paragraph becomes the image, fitted inside the picture's box with its proportions kept; a linked image, a crop and an SVG copy of the old picture are dropped. A value that is no image removes the picture and is reported. The image goes under a media name and relationship id the package does not already hold, so a report this renderer filled can be a template |
| `{{.}}` | the item a section is on |

A path is dotted (`candidate.name`); its first name is looked up in the item a section is on, then in each scope around
it, as mustache does.

**Where a section spans** is the smallest piece of the layout that holds both of its tags:

- opened and closed in one paragraph, it repeats or drops that paragraph (one bullet per item);
- across paragraphs, those paragraphs and any table between them;
- across the cells of one row, that row; across rows of one table, those rows.

A paragraph holding nothing but one section tag goes with the tag, as a standalone mustache tag drops its line. Two
sections in one paragraph or row, a closer that matches no opener, and an opener never closed are a
`TemplateSyntaxException` naming the part.

**Never evaluated.** Every value is inserted after the tags around it were found, so a CV that says `{{…}}` prints
those characters.

**What Word would refuse is repaired:** a table left with no row is removed; a cell, text box or header left with no
paragraph, or a cell ending on a table, gains an empty one. A row whose every cell its sections emptied goes, so a
one-cell row hidden when empty prints no empty bordered box. Each copy of a repeated row or paragraph loses Word's
paragraph ids and its bookmarks, and every drawing is given its own `docPr` id.

**Properties.** `docProps/core.xml` gets the report's title, subject and author, and the creation time; keywords,
description and category are cleared. `docProps/app.xml` loses the template's manager, hyperlink list and part
titles, and names the firm as the company. An earlier candidate's name or address in a template's properties does not
reach a client. Comments, tracked changes and image metadata in an uploaded template are step 4's sanitiser.

## The Standard template

It is kept as its XML parts under `apps/api/src/main/resources/confidentialreport/standard/`, so a change reads as a
diff. Edit the XML there directly; `StandardReportTemplate` zips the parts in memory. Calibri throughout (Carlito, its
metric twin, in the converter's PDF), A4, with a different first page:

- **Cover.** The first page's header has the logo and "Confidential". The body has the candidate's photo where the
  record holds one (`candidate.photo`, an inch and a quarter square, the label moving down beside it so the name stays
  where it is), "Confidential report", the candidate's name, "Candidate for {position}" and a short accent rule. The
  first page's footer has the business unit or client, the date, who prepared it, and a notice.
- **Body pages.** A running header and a footer with "{candidate} · {position} · Confidential" and the page count.
- **Sections, in order:** Candidate details, Package (current and expected), Career summary, Education and training,
  Evaluation, Competency assessment, then the consultant's contact and the credit line. Section numbers are a Word
  list (`decimalZero`), so a section left out never leaves a gap in the numbering.
- **Rows don't split across pages** (`w:cantSplit`), and a heading stays with what follows it.

**Logo.** One of three header lines shows. A print logo (`firm.printLogo`) stands alone. The workspace logo
(`firm.squareLogo`) sits beside the firm's name. With neither, the firm's name is set as a wordmark in the accent
(`firm.wordmark`).

**Accent.** Everything drawn in the accent colour (section numbers, group labels, bullets, the cover's rule, the
wordmark, the consultant's bar) is drawn in `#1F2A37` in the XML. `ReportAccent.DEFAULT` is used for nothing else, and
`StandardReportTemplate.branded(accent)` recolours it. The ten-segment rating bars are pictures,
`CompetencyBarPainter`'s, painted in the accent at twice the size they are shown. Shaded table cells would have needed
attribute tags.

**Fields.** `StandardReportFields` words a `ConfidentialReport` for the template:

- figures grouped in thousands, the date spelled out ("4 October 2026");
- the cover's notice;
- the consultant's "Title, Firm" and "email · phone" lines;
- the competencies' points and overall score, worked out in `ReportCompetencyGroup` and `ReportCompetencies`.

A part with nothing in it is left out of the values, so its section drops out of the document. Its labels, and the
template's own headings, are `ReportLabel`s a super admin can reword (`docs/platform-wording.md`); the workspace's
words are `ReportWording`'s ("Business unit" / "Client").

**Starting point.** `startingPoint(accent)` is the template still tagged, in the workspace's accent, without the credit
paragraph. An admin changes it in Word and, from step 4, uploads it as their own.

## Branding (Settings → Confidential report templates)

`app_lm_report_settings` (V272) has one row per workspace, written on the first save. Without a row, the defaults apply:

| Setting | Default | Notes |
|---|---|---|
| `accent_colour` | `#1F2A37` | `#RRGGBB`, upper case (CHECK) |
| `show_credit_line` | true | "Prepared with Uncava", on Standard's last page only |
| print logo | none | `print_logo_*`: storage key, type, the name it was uploaded under, size; all or none (CHECK) |
| `default_attachments` | `["CV"]` | the document categories a new draft ticks (V274); never `CONFIDENTIAL_REPORT` or `CONSENT_EVIDENCE` |

**Logo order.** A report is drawn with:

1. the print logo, where an admin uploaded one;
2. otherwise the copy of the workspace logo that email signatures already keep (`EmailImageService.logoOf`), never the
   logo's own address fetched while a report renders;
3. otherwise no logo (`ReportBrandingReader`).

**Uploading a print logo.** The upload is read by `EmailImageEncoder.printLogo`:

- PNG or JPEG only, refused past 40 megapixels;
- fitted inside 2400 × 1200 and never enlarged;
- written again, so only the pixels survive.

The bytes go to `ws/{workspace}/report-settings/` before the row changes. A replaced or removed file is deleted after
the row has changed; a failed delete leaves an unreferenced file, never a row naming a missing one. The page warns
under 600 px wide.

**Routes.** `REPORT_TEMPLATE_MANAGE` (V272, ADMIN) for every change; `PROJECT_BROWSE` (any staff member, never a pure
client) for reads:

| Route | Gate | Answers |
|---|---|---|
| `GET /api/v1/report-settings` | staff | the branding, `printLogo` or null, `workspaceLogo`, `pdfPreview` (the converter converts Word), `defaultAttachments` |
| `PUT /api/v1/report-settings` | manage | `{accentColour, showCreditLine, defaultAttachments?}`; `#` and case optional; categories left out keep those saved |
| `PUT /api/v1/report-settings/print-logo` | manage | multipart `file`, ≤ 2 MB |
| `DELETE /api/v1/report-settings/print-logo` | manage | back to the workspace logo |
| `GET /api/v1/report-settings/print-logo` | staff | the logo's bytes, `no-store` |
| `POST /api/v1/report-settings/preview?format=pdf\|docx` | manage | Standard on the fictional Alex Morgan (`SampleConfidentialReport`, a drawn grey silhouette for a photo), prepared by the caller, in the branding on screen, saved or not |
| `GET /api/v1/report-templates/standard/starting-point` | manage | the tagged Word file |

**Previews.** A PDF preview spends `RateLimitGuard.checkDocumentPdfConversion`'s budget before anything is rendered,
then goes through the converter. With no converter configured, `pdfPreview` is false and the page downloads Word instead. A PDF asked for anyway
is `DOCUMENT_PDF_UNAVAILABLE`.

**Audit.** Every change is `REPORT_BRANDING_UPDATED`, with `kind` `colours` (and `defaultAttachments`), `logoSet` or
`logoRemoved`. Settings → Security → Audit log, *Settings*, reads it.

**Errors.**

- `REPORT_LOGO_UNREADABLE`: not a PNG or JPEG.
- `REPORT_LOGO_TOO_LARGE`: over 2 MB; the page also refuses it before sending.
- `VALIDATION_FAILED` on `accentColour`, and on `defaultAttachments` for an unknown category or another report.

**Screens.**

- `/settings/report-templates` lists Standard, built in, the default and ready. Its ⋯ has Branding and Download as a
  starting point.
- `/settings/report-templates/standard` is the branding page. A logo is kept the moment it is uploaded. The colours
  and the credit line wait for Save branding. The cover and last page are drawn small in the branding on screen
  (`StandardPreview`, on the `u-paper*` tokens, which stay white paper in dark mode). "Download full preview" saves the
  real document.
- The page warns below 4.5 : 1 contrast against white, and saving is still allowed.
- Attach by default ticks the categories every new report attaches (CV, Cover letter, Reference, Certificate,
  Assessment, Other), and waits for Save branding too.
- Upload and default templates come in step 4.

## Creating a report (`ConfidentialReportService`, V273)

One report per person per position: `app_lm_confidential_report` holds the latest draft, its job and, once created, the
person document it was filed as.

**Lifecycle.**

| Status | Means | Next |
|---|---|---|
| `queued` → `running` | `POST` asked for a draft; `ConfidentialReportWorker` is making it | `review`, or `failed` |
| `review` | the draft waits for the researcher | Keep as draft, Create, or discard (never once a report was created) |
| `created` | filed in Documents; the draft is kept, unless a newer one expired | edit and Create again (a new version of the same document), or start a new draft |
| `failed` | `cvUnreadable` (pick another CV, or none), `aiUnavailable`, `processingRestricted`, `stoppedUnexpectedly` | start again, or discard (never once a report was created) |

**Expiry** (`ConfidentialReportDraftExpiry`, V275). A draft in review, or a failed one, that nobody has changed for
30 days (`lightmove.retention.confidential-report-drafts-after`, whatever `RETENTION_ENABLED` says) expires, hourly
(`lightmove.retention.sweep-interval`) over the workspaces V278's resolver names. "Changed" is the draft's own clock
(`draft_changed_at`, every write the application makes to the row), not `updated_at`, which a deleted CV version,
document or account also moves. One never created goes with its row, as a discard would. One started over a created
report goes alone: the row is that report again, `created` with no draft, so Edit and re-create waits for a new
draft, and a Keep or Create still open on it is `CONFIDENTIAL_REPORT_NOT_READY` (a never-created one, gone with its
row, `NOT_FOUND`); the panel then says why before it closes. A draft being made is the worker's. The report answers
`expiresAt` while it can expire, and the card names the day in the draft's last week. Neither that line nor the
expired note on Edit and re-create is in the mockup yet: both are copy of ours, to be drawn.

Starting replaces the draft there, so it names the report's `version` as the caller last read it (null for none): over
a draft, in review or kept beside a created report, any other is `CONFIDENTIAL_REPORT_STALE`, so a stale tab never wipes
a colleague's edits. A failed report, or a created one with no draft, has nothing to lose and needs none.
Starting is refused while a draft is being made (`CONFIDENTIAL_REPORT_IN_PROGRESS`), before any AI budget is spent:
start, keep, Create and discard each take the row's lock first, so two presses at once are answered one after the
other, and two first starts racing to the insert lose on `app_lm_confidential_report_person_uk`, which
`GlobalExceptionHandler` answers the same. Whether AI is on is decided once, at start, where the budget is spent
(`ai_allowed`); the worker asks the model only where it was on then and still is. Starting again over a created report
replaces its draft and keeps its document, so the next Create stacks a version. A created report is never discarded
(`CONFIDENTIAL_REPORT_ALREADY_CREATED`), nor is a draft started over one: the document is on file and the row is what
links the next version to it. Nor is a draft being made (`CONFIDENTIAL_REPORT_IN_PROGRESS`), which would leave the
worker running for a report that is gone. A draft discarded while Create files its document leaves that document in
Documents, Create answers `none`, and the next Create starts a document of its own.

**The worker.** `ClaimedJobDrainer` (now in `core/concurrent`), woken after the asking transaction commits and on a
tick (`lightmove.confidential-report.worker-tick`, 30 s). It walks only the workspaces V273's resolver names, claims in
`WorkspaceScope`, and before each model call beats the claim's heartbeat and reads the person's restriction again (one
restricted since fails `processingRestricted`, and the model is asked nothing more). It writes its result under a row
lock fenced on the claim's token, so a report claimed again after a stall (5 minutes; three claims at most, then
`stoppedUnexpectedly`) or discarded meanwhile is left alone, and with it which reads the model was asked, drafted or
failed. No transaction is held across a model call. One AI use (`AI_ENRICH`) is recorded against whoever asked, once
the draft is written and only if the model was asked.

**Sources, each kind in its own order** (`ReportDraftBuilder`, no model call and no database):

| Values | Order |
|---|---|
| Position, business unit or client | the position |
| Prepared by, and the consultant's lines | whoever presses Create, from their account; not a draft value |
| Name, location, notice, available from, mobility | the record; a call nobody has applied where the record has none; **both, unsettled**, where a call's location or notice differs |
| Current role | the CV's, unless the CV is out of date; then the record's |
| Languages, career, education, training | the CV (`confidential-report-cv-facts`), then the record |
| Nationality | the citizenship the team recorded or confirmed (the Background section, `PersonBackgroundService`, #1468), by its country's name; never a model's |
| Contact | a personal email and a personal phone from the record, the primary first; never a work one, nor one of no known kind (`ContactKind.fromValue`, any case) |
| Summary, what they bring, working style, motivation | the Assessment tab's report; for motivation, then a call; then `confidential-report-narrative` |
| Package, competency scores | read live at Create from the record and the Assessment tab, never kept in the draft |
| Photo | the person's stored photo (`PersonRecordService.storedPhotoOf`), read live at Create and preview, cropped square and written again as a 600 px JPEG (`EmailImageEncoder.reportPhoto`); none, or one that is not a JPEG or PNG, leaves the cover without it. Never kept in the draft and never sent to a model. An uploaded template's Photograph is filled the same way |

A call's value is the newest suggestion with text for it (`CallEvidence`): one with none is passed over, so it neither
blanks a value nor hides an older call that has one. `concerns` from the Assessment's report is never used.
**Notices** on the draft: `noCv`; `cvMayBeOutOfDate` (the CV holds no current role, or holds one at another employer,
while the record has the person in a role); `aiOff`; `assessmentDraft` (the assessment is a draft with something in
it).

**The model's two reads.** Both run only while the workspace has AI-drafted assessments on (`draftAssessments`), at
start and when the worker reads; both read contacts redacted (`ContactRedaction`) on the whole text before it is cut
to its share, so a cut never leaves part of an address, and the package on file never reaches either (a call or a
note may still mention pay, so what is written is screened, below). Only a version of one
of the person's CVs is read (`PersonDocumentService.attachableCvVersionOf`): another document is `VALIDATION_FAILED`
on `cvVersionId` at start, and a version since recategorised reads as none.

- `confidential-report-cv-facts` (`CvFactsReader`): the CV, up to 20,000 characters. Every item carries a snippet,
  and code keeps an item only where its snippet grounds it and its title, employer, school or language is in the CV;
  a reworded remit, level or date is cleared, an achievement not found word for word is dropped (four at most a role).
  Told never to record a date of birth, age, marital status, nationality, gender or pay.
- `confidential-report-narrative` (`ReportNarrativeWriter`): only the parts nobody wrote, from the CV (or, with none,
  the record's career lines, under a line saying no CV was chosen that is the prompt's and never quotable), this
  position's call transcripts (12,000 in all, newest first; a call too long for what is left keeps its start and its
  end, timed as the transcript sheet times it, `CallTranscriptText`) and the notes (6,000). Each part cites one to
  three passages, and code keeps a part only where one grounds it. A passage counts only in the career, the words
  said and the notes' own text, never in what the reader wrote around them, a call's heading, a speaker's name or a
  note's date (`QuotableMaterial`). A part stating an age, family, nationality, gender, religion, health or ethnicity,
  or a sentence naming pay with a sum or a share in it, is not kept, whatever it cites (`SensitiveAsks`; kept narrow,
  so a healthcare career or a revenue figure is still written). A guard refusal is asked again without the
  transcripts; refused again, nothing is written.

Both prompts have an eval subject and a synthetic pack in the platform console (`docs/eval/README.md`):
`CvFactsEvalSubject` with `CvFactsChecks`, `ReportNarrativeEvalSubject` with `ReportNarrativeChecks` and a judge rubric,
both checked on the model's own answer before the code drops anything.

`VerbatimText` does the comparing: case, whitespace, curly quotes, every dash (and the minus sign) folded, invisible
formatting characters (soft hyphens, zero-width spaces) dropped. **A passage that grounds something** — a CV item's
snippet, a part's quote — must be at least twelve characters once folded (`SHORTEST_PASSAGE`): a "2019" or a "the" is
in almost any material. A value copied from the CV — a title, a date, a level — may be any length. Neither prompt sees
another report: a filed confidential report is left out of `CandidateMaterialService`'s material.

**The draft** (`ReportDraft`, jsonb): fields (`DraftFieldKey`), each a value with its source (`record` · `position` ·
`you` · `cv` · `assessment` · `ai` · `call` · `none`), where from, the passages it rests on, and the alternatives where
the sources disagree (`settled` false until one is picked or written). Career, education and training are entries
edited as text; an employer's roles are lines (`CareerLines`): `Title · Dates`, a remit line, `- achievement`; the
separator is a `·` standing alone (a role with no dates keeps it, `Title ·`), and what is written always reads back as
the same roles. The employer's span is worked out from its roles. Each list and entry is held, when drafted, to what
the review panel may send back (`ReportDraftLimits`: 30 entries, a heading of 200, text of 4,000, an employer's lines
past it left off whole), since the panel sends a whole list when one entry changes. Edits (`ReportDraftEdits`): a value
sent back unchanged keeps its source, a changed one is `you`, a pick takes the alternative's source and quote.

**Create** keeps the edits, refuses an unsettled draft or one naming nobody (`CONFIDENTIAL_REPORT_NOT_SETTLED`, the
edits kept), then `ReportAssembler` adds the package and competency scores as they are now (the competency section is
left out until something is scored), renders Standard in the workspace's branding, and files it as a person document
(`docs/candidate-documents.md`, "Made by Uncava"): category `CONFIDENTIAL_REPORT`, titled "Confidential report ·
{position}", named `{Candidate_Name}_Confidential_report.docx` (`ConfidentialReportFiler`). Before filing, Create
moves the version on under the row's lock, edited or not, so a second Create read at the same version (a double
click, a second tab) is `CONFIDENTIAL_REPORT_STALE` rather than filing a document of its own; a refused Create moves
it too. Its last write is fenced on the version Create kept: a draft started meanwhile stays as it is, and only the
document is linked, so the next Create stacks a version on it.

**Routes**, all the position's staff (`WORK_EXECUTE`), under `/api/v1/projects/{projectId}/candidates/{candidateId}/confidential-report`:

| Route | Does |
|---|---|
| `GET` | the report, or `{status: none}` |
| `POST` | `{template?, templateId?, cvVersionId?, version?}` → 202 queued (which template: "Reports in an uploaded template"). Spends `LlmBudget.CONFIDENTIAL_REPORT` and a fair-use check only while AI is on |
| `PUT /draft` | Keep as draft: `{version, fields?: [{key, value?, picked?}], career?, education?, training?, attachments?, written?}` |
| `POST /create` | the same body, then Create |
| `GET /pdf` | the created report as a PDF, its attachments after its last page (below); the DOCX is the document's own route |
| `POST /preview` | the Keep body, its edits applied but kept nowhere, as a PDF of the report alone; read at `version` (`CONFIDENTIAL_REPORT_STALE` otherwise); spends the PDF conversion budget; `DOCUMENT_PDF_UNAVAILABLE` with no converter |
| `DELETE` | discard a draft or a failed one, never one being made; 204 |

A restricted person is refused at start and at Create (`PERSON_PROCESSING_RESTRICTED`); one restricted while drafting
fails `processingRestricted`.

**Errors.** `CONFIDENTIAL_REPORT_IN_PROGRESS`, `CONFIDENTIAL_REPORT_NOT_READY` (keep or create with no draft to review),
`CONFIDENTIAL_REPORT_NOT_SETTLED`, `CONFIDENTIAL_REPORT_STALE` (the draft changed since it was read),
`CONFIDENTIAL_REPORT_ALREADY_CREATED`, `CONFIDENTIAL_REPORT_TEMPLATE_UNAVAILABLE`, `CONFIDENTIAL_REPORT_TEMPLATE_CHANGED`,
`CONFIDENTIAL_REPORT_TEMPLATE_GONE` and `CONFIDENTIAL_REPORT_TEMPLATE_BROKEN` (above); `VALIDATION_FAILED` on `cvVersionId` (not one of the person's CVs), `picked`,
an unknown key; the attachment refusals below.

**Audit.** `CONFIDENTIAL_REPORT_REQUESTED` (with `cvSent` and `aiAllowed`), `CONFIDENTIAL_REPORT_CREATED` (with the
document and how many attachments it pinned), `CONFIDENTIAL_REPORT_PREVIEWED` (a draft's PDF downloaded, nothing kept),
`CONFIDENTIAL_REPORT_DISCARDED`; the filing itself is the document's own `PERSON_DOCUMENT_ADDED` or
`PERSON_DOCUMENT_VERSION_ADDED`.

## Attachments (step 3.3, V274)

The person's own documents can follow the report in its PDF, untouched: each file's own pages, no retyping and no AI.
Only the PDF carries them; the DOCX is the report alone.

**Which.** A new draft ticks the categories report settings name (`ReportAttachments.defaultsFor`): of CVs only one,
the one the draft read, else the first on file (the primary CV first); every document of each other category ticked.
The researcher ticks, unticks and orders them on the review panel, and Keep and Create send the list whole, as
document ids in the order their pages follow (`ReportDraft.attachments`, at most 10). The server keeps only what can
be attached: one of this person's documents, never another confidential report, whose newest version is a PDF, a PNG
or JPEG, or a file the converter lays out here (Word, ODT, RTF); anything else is dropped in silence.

**Pinned at Create.** Create pins each document's newest version with its file name then
(`app_lm_confidential_report.attachments`, `ReportAttachment`), so a later PDF carries the same files. It is kept
through a new draft until the next Create. Before filing, Create opens every PDF and image, refusing what binding
would refuse later, and nothing is filed:

- `CONFIDENTIAL_REPORT_ATTACHMENT_PROTECTED`: a password on the file, or only on its permissions;
- `CONFIDENTIAL_REPORT_ATTACHMENT_TOO_LONG`: over 60 pages;
- `CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE`: not the PDF or image it was filed as, an image claiming over 40
  megapixels, or a Word file the converter refused;
- each naming its `documentId`; and `CONFIDENTIAL_REPORT_PDF_TOO_LARGE` past 150 attached pages or 40 MB.

A Word file's pages are only counted when the PDF is made, so its refusals come then.

**The PDF** (`ConfidentialReportPdfService`, `ReportPdfBinder`). The filed document's newest version as Documents makes
it (`PersonDocumentService.pdfOf`, its rate limit and audit), then each pinned version still on file: a PDF page for
page, a Word file as the converter lays it out, an image fitted on an A4 page of its own orientation, never enlarged.
Each has a bookmark to its first page — "Confidential report", "Curriculum vitae", "Reference – {title}" — and the PDF
opens on them. An attachment's bookmark drops a leading repeat of its kind from the title, so
"Reference_Al_Rostamani_Group" reads "Reference – Al Rostamani Group". What an attachment would run when opened or
clicked (its open action, document actions, scripts, embedded files, its form, attached-file annotations and every
annotation's action but a link's address or page) and its own bookmarks are left behind; a form field still shows its
value. Each Word, ODT or RTF attachment spends the PDF conversion budget once, before binding, as its own download
would. Everything is held in
memory (on Cloud Run a temporary file is memory too), two binds at a time per instance, the output at most 64 MB. A
version deleted since is left out, and the report's `attachments[].onFile` says so. Each attachment that leaves is
`PERSON_DOCUMENT_DOWNLOADED` on its own document, `format` pdf, with `carriedBy` the report's document. A restricted
person's PDF is refused.

**Screens** (`features/confidentialreports`; `PositionExecutiveAssessment.dc.html`, `PositionConfidentialReport.dc.html`).

- **The Assessment tab's card** (`ConfidentialReportCard`), under the scores, follows the report: Create confidential
  report; Creating the draft (polled every 2 s while the server drafts; a read that fails on its way skips a beat, a
  refused one stops it); Draft ready with what waits (Review draft, ⋯
  Discard draft); created, with PDF (where the converter takes Word; `GET …/pdf`, its attachments at the end, named in
  its title) and DOCX downloads of the filed document and ⋯ Edit and re-create, Start a new draft, Open in Documents,
  headed by what the PDF carries — or, with a dot on the ⋯, which attachment was deleted and is left out; failed, with
  why and Try again. Its line names the report's
  reader through the workspace's vocabulary: the hiring manager in a company workspace, the client contact at an
  agency.
- **Create** (`CreateConfidentialReportDialog`): Standard, and the CV — every file of every CV, the primary CV's latest
  first, or No CV. With none on file it says so and offers Upload a CV, filed as a new CV document whatever it is
  called; Start is held while it uploads. Start is held when the person's documents could not be read, and the dialog
  says so. A retry after `cvUnreadable` starts from no CV.
- **Review** (`ConfidentialReportReview`): every value in the report's order with its source chip (Record, Position,
  CV, Assessment, AI wrote, Call, You; Needs input, Pick one), Where this came from for its passages, and the notices.
  A disagreement is radio choices, or a value written instead ("Write it yourself" / "Pick from the sources
  instead"); a blank part says it is left out. The package and the consultant are shown as the record and the caller's
  profile hold them, the competencies as the Assessment tab scores them, none editable here. Create is held while a
  value waits to be picked, a disputed value is blank, or the name is blank. Keep as draft, the close button and
  Escape all keep the edits, unless a Keep just failed or the draft is stale: then the review closes without saving.
  On `CONFIDENTIAL_REPORT_STALE` a Reload button reads the draft again, and Keep and Create wait until it is used.
  Only what was touched is sent, so everything else keeps its source.
- **Attach at the end** (`ReportAttachmentList`), the review's last section: the person's documents that can be
  attached, the ticked first in their order, each with its category and how it goes in. A ticked one is dragged, or
  moved with the arrow keys on its handle. Upload a document files one as the person's (category guessed from its
  name) and ticks it; a file already on file with the same bytes ticks that one instead. The one Create refused is
  marked until it is unticked.
- **Preview PDF**, in the review's header where the converter takes Word: the draft as it stands, the edits on screen
  included, drawn as Create would draw it and downloaded; nothing is kept or filed. The report alone: the attachments
  follow it only in the created report's PDF.
- **Create from another template** on the card, step 4.2b: "Reports in an uploaded template" below.

## Uploaded templates (step 4.1a, V276)

A firm's own Word template is uploaded once, read once by the model, tagged, and confirmed by an admin before anyone
uses it. Reports in it are the next section's.

**Upload** (`ReportTemplateFiles`, `DocxSanitiser`): a `.docx` by its bytes and name (a PDF is
`REPORT_TEMPLATE_NOT_WORD`), at most 10 MB (`REPORT_TEMPLATE_TOO_LARGE`), within `DocxPackage`'s bounds
(`REPORT_TEMPLATE_UNREADABLE`), with no macros or ActiveX controls, found by part, content type or relationship
(each read as XML, so neither an encoding nor a character reference hides one) wherever they are kept (`REPORT_TEMPLATE_HAS_MACROS`; refused, never cleaned). It is then cleaned and kept that way,
every XML part wherever it lives and however its name is cased:

- what reaches out: external relationships (hyperlinks stay), an attached template, and fields that fetch or run on
  update (`INCLUDEPICTURE`, `INCLUDETEXT`, `LINK`, `DDE`, `DATABASE`…), read piece by piece however a run packs them,
  which keep the text they last showed;
- what runs elsewhere: embedded OLE objects and packages, with their relationships and the elements naming them;
- what carries an earlier document: comments and the people who made them, tracked changes (insertions kept, deletions
  dropped), content controls bound to custom XML (unwrapped, the XML removed), document variables, custom properties,
  the page-one thumbnail, an imported chunk, its authors, company and hyperlink list, and its pictures' EXIF, XMP and
  text chunks.

A relationship id is removed only from the part it belongs to: the same `rId1` in a header is another relationship.
Fonts the PDF converter does not carry (`ConvertedFonts`, beside the converter) are named (`fontWarnings`): the PDF uses
a close match, the Word file keeps them. At most 20 templates a workspace (`REPORT_TEMPLATE_LIMIT`; two uploads at the
same moment can pass it by one). A name given is at most 120 characters; one taken from the file name is cut to fit.

**Already tagged.** A file whose text carries `{{…}}` tags is read as it is, with no model (`TaggedTemplateReader`):
every tag must be a field below (in a repeat, the field's last name), a part written to an instruction
(`custom.name` at the top, `customName` in a repeat), a rating level (`level`, `levelBar`, `levelSymbols`, `levelIsN`
in `competencies.rows`; `ratings.rN.…` for a fixed framework), or every tag one of Standard's own — Standard's starting
point changed in Word (`standardTags`, filled as Standard is). Otherwise `REPORT_TEMPLATE_TAGS_UNKNOWN` naming them
(`tags`), or `REPORT_TEMPLATE_TAGS_BROKEN` where they do not pair up or do not draw. A part written to an instruction
waits for one, and keeps the tag the file gave it whatever its label is changed to.

**Reading** (`ReportTemplateWorker`, `confidential-report-template-map`, `LlmBudget.REPORT_TEMPLATE` spent at upload,
replace and read again). `DocxOutline` names every paragraph (`d.p12` in the body, `h1.p2`, `f1.p1`) and table row
(`d.t2.r3`), the same on every read of the same file; a text box once, from Word's own copy, its older copy edited in
step. The model sees one line per paragraph (style, list, picture, text box, row and cell of the row's cells, text cut
at 240 characters, contacts removed; over 60,000 characters is `tooLarge`) and the fields below, and answers the
template's sections, its parts (the firm's own consultant block and every sample word in a fixed sentence included),
its repeats (the first example unit only, its own `parts` — every value inside that unit — and `examplesTo`, the end
of the further examples after it, a paragraph id in a table taken to its row; a repeat given as paragraphs of
different rows of one table is taken to those rows), its places
offering two layouts ("… or …") and its rating, its level names read from the legend. `TemplateMapChecks` holds the
answer to the template: ids it names exist, words it replaces are in their paragraph, fields fit the part (a value, a
list, prose, a picture), a field of a repeat sits inside one, repeats are runs of one table or one part that nest
rather than cross, choices' options do not overlap, a rating's cells are in its rows, a second replace in a paragraph
does not take words the first already took, a picture part has a picture to replace, and a bar a picture in each row
it is drawn in (else it is written as the level's name, flagged). A repeat's own parts are checked with the rest, in
the template's order. A narrative filled from a list is a list; a list filled from a one-line field (languages) is a
value, and a list written to an instruction is prose. A repeat
the reading was unsure of flags each part inside it. Repeats are checked outer first. A repeat over table rows whose
trailing rows hold nothing filled, each shaped as a row of the item before them (lines, bullets and styles per cell), is
cut to that item and the rest become its examples; the reading's own examples must start right after the item, run in
one table or part, and hold nothing filled, no other repeat's edge, no rating and no layout choice. A repeat cut, or
whose examples were refused, or with nothing filled inside it, is flagged; so is one starting on a heading row (fewer
cells than its widest row, nothing used in it), started after it instead. Prose or a value put over a section's
heading (replacing the whole paragraph) goes on the empty line right under it, or stays and is flagged where there is
none. A role's title or dates in an employer block
with no roles repeat becomes the employer's latest title or years; any other field outside its repeat is dropped to
"not understood". A part the reading could not place is always flagged, and a rating whose levels have no names.
`TemplateMapReader` logs how many parts, repeats, choices, ratings and examples it dropped, never their text. A part whose words, label, instruction, the rest of its line or
the label cells beside it ask age, birth, marital status, nationality or gender is only ever its sensitive field,
never written by the AI; one asking religion, health, disability or ethnicity is kept as the template has it, flagged.
Each is matched as a whole word ("Agency" is not age, "Partner's comments" is not family, a family business is not
one), in English, Polish, German, French, Spanish, Italian and Arabic (`SensitiveAsks`). What does not hold is dropped, or kept and flagged.

**Fields** (`ReportTemplateField`): report date; firm name and logo; position and client; the consultant's name,
title, email and phone; the candidate's name, current title and employer, location, contact, email, phone, languages,
notice, availability, mobility and photograph; sensitive nationality, age, marital status and gender; the package's
currency, current total, base, bonus, allowances and long-term incentive, expected total, base and note; career
(each employer's name, years and latest title, each role's title, dates, remit and achievements); education and training (name,
when, detail); the evaluation's summary, what they bring, working style and motivation; competencies (name, weight,
score); and `custom`, a part the template asks for that no field holds, written by the AI to its instruction (below).

**Tagging** (`TemplateTagger`): the tagged copy is a function of the file as uploaded and the reading, so every change
on the review page tags it again from the start. Values first (in a paragraph's place of the words it replaces, or of
the whole paragraph, with any symbol, tab or break between those words; a highlighter on the example it replaced, the
template's mark for what to fill, is taken off); a repeat's edge rows (or lines outside a table) that the removals below
empty are trimmed off it first, so no blank row prints per item; then the sections around them from the innermost out —
a part hidden when empty wraps its table row where it is the row's only value, else its paragraph; then each repeat;
then the rating's row; last the removals (a layout not kept and the "or" between its options — up to three lines outside
any table, a layout's own text — example bullets after a list, the rating's example rows, a repeat's further examples
unless the admin keeps them, a part left out and its dropped lines, and leftover text the admin removed; an edge of a
repeat, of the rating or of a row a part hidden when empty wraps is emptied, never removed, or the tag in it would go
too; a table row whose every line is removed, blank ones aside, goes with them). A replace never lands inside a tag
already written. The copy is drawn twice before it is kept: empty, and on the fictional candidate with every section
filled (`TemplateReportFields.probe`, the firm's logo included), so a tag inside a repeat is drawn too. A file
carrying Standard's own tags is drawn as Create draws it (`StandardReportFields`), once for each logo kind, since each
opens its own section: one whose bar or logo picture was deleted is `REPORT_TEMPLATE_TAGS_BROKEN` at upload. Where a reading's sections cannot be
drawn, the repeats and rating are dropped and every part they held flagged rather than the reading lost; an admin's
change that cannot be drawn is refused (`VALIDATION_FAILED`) instead. "Not disclosed" for an empty sensitive value is
the report's to write (below), not a tag's.

**Leftovers** (`TemplateLeftovers`, found again every time the copy is tagged). A paragraph no part fills and nothing
removes whose remaining words read like the template's example — three or more x's, a run of zeros (`00/0000`,
`000.000,00`), a sample date (`xx.xx.2026`, `dd.mm.yyyy`), "Lorem ipsum", "Company Name", "Name of Candidate", "Job
title", "School name", "Firma" and the like — or that holds an email or phone, is listed with its words (contacts
taken out) and its reason (`placeholder`, `contact`). So is a bullet no part fills inside a repeat: it would print once
per item.
So is one naming an example the reading replaced elsewhere — the sample firm, consultant, candidate, client, position
or employer, matched on letters and digits alone, so a footer's "Alac Partners" or a web address built from it is
caught (`placeholder`).
Each counts as unconfirmed until an admin keeps it (every report prints it) or removes it (taken out of the tagged
copy); the word stays with its paragraph through every re-tag and a reading again. A file tagged by hand has none.

**Rating** (`TemplateRating`): the rows, the cell naming each competency, how a level is drawn (`bar` a picture,
`columnMark` a mark under a level's column, `word`, `symbols`), the levels lowest first, and bands: the score out of
10 each level from the second starts at, equal by default (five levels: 2, 4, 6, 8; a score on a boundary takes the
higher level). Example rows become one row repeated per competency; a fixed framework's rows stay. The response's
`rows` are what the rows name, whichever they are.

**Review** (`ReportTemplateReview`, against the version the page read, else `REPORT_TEMPLATE_STALE`; that `version`
names the file as well as its changes, so a page read before a Replace never changes or publishes the new file): what fills a part
(kind, field, a custom part's label and instruction, what an empty value does; `removed` leaves it out of every
report); a part confirmed as read (for one not understood, kept as written); the layout kept; a repeat confirmed, its
further examples kept or taken out — never one with nothing filled inside, which would print the template's example
once per item (`VALIDATION_FAILED`: read the template again with a hint), and a change that takes a repeat's last
filled part flags it again; leftover lines kept or removed; the rating's level names, bands and whether its rows
are examples. A change that moves a tag tags the file again outside the
row's lock and is kept only where nobody changed it meanwhile. A file tagged by hand keeps its tags: change them in
Word and replace the file (`REPORT_TEMPLATE_TAGGED_BY_HAND`). A custom part is refused where it would write any of the
sensitive things above. While a file is read, a change, publish, preview or tagged download is
`REPORT_TEMPLATE_BEING_READ`; publish then waits until no part, repeat, choice or rating is flagged and every leftover
is decided (`REPORT_TEMPLATE_NOT_READY`, also a preview of a reading that failed). Read again with a hint keeps the parts already confirmed where the new reading puts a part at
the same place, and the tagged copy it replaces is deleted. A new file or a reading again makes the template a draft;
if it was the default, new reports go back to Standard until it is published and made the default again
(`REPORT_TEMPLATE_NOT_PUBLISHED` for a draft). A file's first reading names its language; an admin may change it, and
reading again keeps theirs.

**Routes** under `/api/v1/report-templates` (`REPORT_TEMPLATE_MANAGE`; the list `PROJECT_BROWSE`):

| Route | Does |
|---|---|
| `GET` | the uploaded templates: status, default, where reading is, parts filled and to confirm |
| `POST` (multipart `file`, `name?`) | upload; 201 with the template, read at once where tagged, else queued |
| `PUT /default` | `{templateId}` a published template, or null for Standard |
| `GET /{id}` | the review page's template: sections with parts, repeats and choices; the rating; leftovers; every field |
| `PATCH /{id}` | `{name?, language?, defaultAttachments?}` |
| `PUT /{id}/file` | a new file, a new version, read again; the template is a draft again. Earlier versions stay with the template until it is deleted |
| `POST /{id}/read-again` | `{version, hint?}` |
| `PUT /{id}/parts/{partId}` · `POST …/confirm` | what fills a part · confirmed as read |
| `PUT /{id}/choices/{choiceId}` · `PUT /{id}/rating` | the layout kept · `{version, levels?, bands, examples}` |
| `PUT /{id}/repeats/{repeatId}` | `{version, keepExamples}`: confirmed, its further examples kept or taken out |
| `PUT /{id}/leftovers` | `{version, paragraphs, decision: keep\|remove}` |
| `POST /{id}/publish` | ready for researchers |
| `GET /{id}/tagged` | the tagged copy, to change in Word and upload back |
| `POST /{id}/preview?format=pdf\|docx` | the tagged copy on the fictional Alex Morgan; a PDF spends the conversion budget |
| `DELETE /{id}` | reports created in it stay in Documents; a default goes back to Standard |

**Audit.** `REPORT_TEMPLATE_CHANGED` (`kind` uploaded, replaced, published, deleted, details-changed, and the review
page's part-changed, part-confirmed, choice-changed, repeat-changed, leftovers-decided, rating-changed, each with
`unpublished`) and `REPORT_TEMPLATE_DEFAULT_SET`. A review change that leaves something to confirm in a published
template sends it back to draft, and a default back to Standard, as a reading again does.

**Screens** (step 4.1b; `SettingsReportTemplates*.dc.html`):

- **The list** (`ReportTemplatesPage`): Standard first, then the firm's own, each with its status, its file and where it
  has got to ("3 parts need you", "ready to publish", "being read"), the Default tag on whichever new reports start in,
  and its actions behind ⋯ with a dot while a draft waits: Make default (Standard, or a published template), Review
  fields, Download tagged template, Replace file, Delete (a confirm that says a default goes back to Standard). The list
  polls while a file is read.
- **Upload** (`UploadTemplateDialog`): a dropped or chosen `.docx` (over 10 MB is refused before it is sent, here and
  on Replace file), then the reading followed step by step by polling the template; once read, what it fills, what it
  did not understand and how many parts wait, and the name researchers see, kept on Review fields or on Close. A
  refusal says why and what to do (PDF, macros, size, unknown tags named). Closing leaves it reading in the list.
- **Field review** (`ReportTemplateReviewPage`, `/settings/report-templates/:id`): the summary and any font the PDF
  matches rather than draws; the report's language and the documents attached by default; each section's parts
  (`TemplatePartRow`) with what the template asks, what fills it (a field, "AI writes it" with its instruction, or "Kept
  as it is", or "Left out of the report") and what an empty value does, grouped under the repeats they sit in; a repeat
  that is flagged, has further examples or holds nothing filled (`TemplateRepeatBlock`: take the examples out or keep
  them, Confirm; one with nothing filled only says to read the template again); each layout choice; "Left as the template has it" (`TemplateLeftoversBlock`: each line Keep or
  Remove, Remove all); the rating scale (`TemplateRatingBlock`: level names and bands checked as they are typed, the rows
  as examples or a framework, kept on Save scale or Confirm). A part not understood offers Keep as written or Leave
  out. Every other change is kept the moment it is made, one after another, each against the version the last
  one left and built from the template as that one left it (so a second change made before the first answers keeps
  the first), and no control is disabled while one is sent, so focus stays where it was. The picker offers only what
  can fill the part: a picture only a picture (`picture`), a repeat's own fields only inside it (`within`, the repeats
  the part sits in, outermost first), and "AI writes it" never for a picture. A flagged part, choice or scale has its
  Confirm; a part the AI writes is confirmed only with an instruction, and one read with no label takes its words as
  one. Confirm holds a part to the same checks a change does. Publish says what holds it. While the file is read the
  page says so and polls; a failed reading says why, and "Read it again" takes a hint. A template deleted elsewhere
  sends the page back to the list. A file tagged by hand keeps its fields, and changes only instructions and empty
  values.

## Reports in an uploaded template (step 4.2a, V277)

**Which template.** `POST` names one: `templateId` (a published template whose current version is read; anything else
is `CONFIDENTIAL_REPORT_TEMPLATE_UNAVAILABLE`, an unknown id `NOT_FOUND`; the template's row is locked while the report
is started, so a delete waits), `template: "standard"`, or neither — the workspace's default while it is published,
else Standard (`template: "uploaded"` with no id is `VALIDATION_FAILED` on `templateId`). The report pins that
template's **version** (`template_version_id`): a file replaced is a new version, which never reaches a draft started
before it; Edit and re-create keeps the pin, and another template is a new start. A template deleted since is
`CONFIDENTIAL_REPORT_TEMPLATE_GONE` at Create and Preview (the version's row goes with it, the pin is set null); the
draft stays until it is discarded or expires.

The review page still changes the pinned version in place (a part's field, label or empty rule, a layout, the
scale), so the draft keeps the places it was written for (`ReportDraft.places`). Create compares them with what the
version asks for now: changed, the draft's parts are laid over the new places — a part in the same place keeps its
words, a new one waits, one no longer asked for goes — the draft is kept, and Create is refused once with
`CONFIDENTIAL_REPORT_TEMPLATE_CHANGED`, so the researcher sees what changed before anything is filed. Preview lays them
over the same way, keeping nothing. While the version is read again, both are `REPORT_TEMPLATE_BEING_READ`.

**The parts it asks for** (`TemplateWrittenParts`): every `custom` part of the pinned mapping is placed once at the top
of the report, or once per employer, role, school or course where the part sits inside that repeat (the innermost one
holding it); one inside the competency rows is never written. The draft carries them as `written`
(`DraftWrittenPart`: tag, label, the role it is for inside an employer, value, source, evidence) on the draft itself
and on each entry; the roles are the ones `CareerLines` reads from the employer's lines. Only a part the tagged copy
draws is placed: never one in a layout the template drops or in the rating's rows. Every part is placed whether or not
the model writes it, so the researcher can fill one the AI left empty; with AI off, or the model unreachable for this
call (the rest of the draft is kept), they all wait for the researcher. Sixty at most at the top and on each entry.

**Writing them** (`TemplatePartsWriter`, `confidential-report-template-parts`, in the worker after the two reads, on
the same switch, budget and fair use): the position, the template's language, one line a part (its id, label,
instruction and, for a repeat's part, the employer, role, school or course it is for), and the same material as the
narrative — the CV (or the record's career lines under the same never-quotable line), this position's transcripts and
notes, contacts out. Sixty parts at most. Each answer cites one to three passages and is kept only where one is in the
quotable material word for word (`QuotableMaterial`, `VerbatimText`, at least twelve characters), and only where it
states nothing `SensitiveAsks` holds back; an id that was not asked is dropped. A guard refusal is asked again
without the transcripts. Never written: a sensitive field (age, nationality, marital status, gender), which is not a
`custom` part.

**Edits.** `PUT /draft` and Create take `written: [{tag, role, value}]` at the top and on each career, education or
training entry; a part is found by tag and role, a changed value is `you`, an unchanged one keeps its source, one left
out keeps its words (`ReportDraftEdits`). Parts follow the entry, never its place in the list: an entry sent back as it
was keeps its own, one under the same heading whose lines changed keeps its employer's part and each role's by the
role's title (and dates, where two share a title), and a new entry, or a new role, starts with its parts unwritten.

**Create** (`ConfidentialReportFiler`): the pinned version's tagged copy is drawn on the report through
`TemplateReportFields.of` (a file carrying Standard's own tags is drawn as Standard is), with the same properties,
document and versions as Standard. A file that no longer draws (one read before its upload checked every section) is
`CONFIDENTIAL_REPORT_TEMPLATE_BROKEN` at Create and at either preview, never a 500. What fills it:

- Every catalogue field from the report as Standard draws it, the package and the scores read live at Create.
- Each written part at its tag: the top level's once, an employer's, role's, school's or course's on its own item.
- Nationality only from the record's fact; any sensitive field the template asks for that holds nothing is "Not
  disclosed" where the part says so, otherwise left as its empty rule says.
- The rating: example rows are the position's scored competencies; a firm's own framework matches each row to a
  scorecard criterion by name (case and spacing aside), and a row with no match is left unrated. A level comes from the
  template's bands, never from the CV.

**On screen (step 4.2b).** The create dialog lists Standard first, then the workspace's uploaded templates from
`GET /report-templates`; one not yet published is shown and cannot be picked ("Not ready yet · an admin is still
reviewing its fields"). It opens on the default (a published uploaded default, else Standard); Try again and Start a
new draft open on the report's own template, and the created card's ⋯ offers **Create from another template** while
another published one exists, opening on the default unless that is the report's, else the first other. Standard is
sent as `template: "standard"`, an uploaded one as `templateId`. `CONFIDENTIAL_REPORT_TEMPLATE_UNAVAILABLE`, or `NOT_FOUND` for one
deleted meanwhile, reads the list again and falls back to the default.

The review panel's subtitle and the created card name the template. The report's own parts are a section, **Written
for this template**, after Evaluation; an entry's sit under its lines, the employer's first, then each role's
labelled with the role's title. While an employer's lines are edited the panel reads its roles as `CareerLines` does
(`lib/writtenParts.ts`, Java's whitespace and all) and keeps each role's part with its role by title and dates, then
title, a role written in showing its parts empty — what the server will place on Keep; a part typed before its own
role's line was corrected stays with it while no role was added or taken away. Only a changed part is sent, by tag and the role it now
sits with, and an entry's list is then sent whole. `CONFIDENTIAL_REPORT_TEMPLATE_CHANGED` at Create clears the panel's
edits (the server kept them in the refreshed draft) and shows the message over the refreshed parts; a draft whose
template was deleted says so at the top and holds Create and Preview.

## Data protection

The settings row holds no personal data: no person and no account, since who changed it is in the audit trail. An
uploaded template is the firm's; what it shows of an earlier candidate is cleaned out of its properties, comments and
tracked changes at upload, and its text reaches the model with contacts removed. Its files sit under `ws/{id}/` and go
with a workspace purge, and with the template. A
print logo is the firm's own, and a workspace purge removes it with everything under `ws/{id}/`. Previews are
generated on a fictional candidate and nothing is kept.

A report's draft is the person's data: staff only, never on `CandidateResponse`. It goes with the person and the
mapping (cascade), with a discard, and after 30 days unchanged (Expiry, above). A subject access export includes it (`confidentialReports`, with
`AiUse.REPORT_CV_FACTS`, `AiUse.REPORT_NARRATIVE` and `AiUse.REPORT_TEMPLATE_PARTS` wherever the model was ever asked for one, whatever it answered
and whether the draft was then written or failed: `ai_read_cv`, `ai_wrote_evaluation` and `ai_wrote_template_parts` are set in the worker's
fenced finish and kept past a new draft, since the document the old one went into stays); the created report is one
of their documents. The pinned attachments name the person's documents by id and file name; a file name stays there
after its document is deleted, so the card can say which is left out, until the next Create or the report goes.
Rows in `docs/gdpr/retention-schedule.md` and `subject-access-export.md`; the DPIA's §4 names both uses.

## Tests

- `DocxTemplateRendererTest` and `DocxPackageTest`: the tag rules above, repairs (a row its sections emptied gone),
  pictures, properties, zip bounds (a part past 16 MB, a name held twice), a section re-entered or copying without end.
- `StandardReportRendererTest`: a full report fills every section with nothing unresolved; a thin record drops what it
  has nothing for; the accent, the credit line, each logo kind, the starting point.
- `ReportSettingsIntegrationTest`: admin versus member versus client seat, the logo's storage lifecycle, refusals,
  previews with and without a converter.
- `StandardBrandingPage.test.tsx` and `ReportTemplatesPage.test.tsx`.
- `ConfidentialReportCard.test.tsx` (uploaded template): the picker's default, a template not yet published, one taken
  back at start; the written parts at the top, per employer and per role, only the changed sent; a role's part kept
  with its role when one is written in above; a changed template; a deleted one; Create from another template.
  `writtenParts.test.ts`, `templatePicker.test.ts`.
- `ReportDraftBuilderTest`: each kind's order of sources, disagreements left to pick, the contact only ever a
  personal one, a call with no text passed over, the evaluation's order, AI off, an
  out-of-date CV, a long career held to the panel's limits.
- `CvFactsReaderTest`, `ReportNarrativeWriterTest`, `TemplatePartsWriterTest`: what is not word for word is dropped,
  an invented title or language, a trivial snippet or quote, a quote of our own heading or speaker label; with no CV
  only the record's lines are quotable; a part stating what is never written; a guard refusal; an unreachable model.
  `SensitiveAsksTest`: the asks in each language, the statements and pay sentences held back, and the near misses
  that are not (a healthcare career, a family business, revenue figures, "Partner's comments"). `VerbatimTextTest`: the folding and the shortest passage.
- `ReportSourceReaderTest`: one call over the whole budget keeps its start and its end; contacts out before a cut.
- `CareerLinesTest` (every role written reads back the same), `ReportDraftEditsTest`, `ReportAssemblerTest`.
- `ReportPdfBinderTest`: the pages in order with a bookmark to each, a landscape image's page, what an attachment
  would run left behind, a password, too many pages, a huge raster, a file that is not what it was filed as.
- `ConfidentialReportIntegrationTest`: start → worker → review → create into Documents → create again as a version,
  contacts never in a prompt; keep against a version; two Creates at once file one document; AI off; a CV with no
  text; only a CV is read; a restricted person, and one restricted while drafting; a draft being made is not
  discarded; a failed draft still names its AI uses; a stale claim taken again, then given up after three; a client
  seat, an unseated member and another workspace; a draft started over a created report is not discarded, and the
  export still names the AI that drafted the first; the PDF carries the ticked documents in order, bookmarked, and
  leaves out one deleted; a password-protected attachment is refused at Create, naming it, before anything is filed;
  a preview draws the panel's edits into the file converted and keeps nothing, and is refused at an old version or
  with no name; a draft unchanged a month expires, with its row where none was created, alone where one was; one
  being made is left however old, a failed one expires, and `updated_at` alone moves nothing.
- `ReportAttachmentList` through `ConfidentialReportCard.test.tsx`, and `reportAttachments.test.ts`.
- `DocxOutlineTest`, `DocxSanitiserTest`: stable ids, both text-box copies, a replace clear of tags, a tag's highlighter
  taken off, a symbol between the words replaced gone with them; comments, tracked
  changes, bound data, properties, thumbnails, fetching fields (one run holding a whole field too), ids per part, a part
  named in another case, OLE objects and packages, macros and ActiveX wherever they are kept, image metadata, fonts.
- `DocxXmlTest`: a part nested past 300 elements is refused as unreadable.
- `TemplateMapChecksTest`: what holds, an unsure repeat, the sensitive guard over the row and the instruction, whole
  words, overlapping replaces, a list narrative, a picture part with no picture, a bar with none; a repeat over several
  examples cut to one, the reading's examples held, an empty repeat flagged, a repeat's own parts filling it and
  examples named by a paragraph taken to its row, a repeat held to whole rows and started after a heading row, a
  one-line list a value and an instructed list prose, prose over a heading moved under it or flagged, a field outside
  its repeat remapped or dropped, a part not understood never sure, nameless levels flagged (`SampledReportTemplate`).
- `TemplateLeftoversTest`: placeholders, a sample date and contacts found with contacts out of their text, a bullet no
  part fills inside a repeat, a sentence with every sample filled, a sample name left in a footer, a decision kept by paragraph, none for a file tagged by hand.
- `TemplateTaggerTest`, `TemplateOutlineTextTest`, `ConvertedFontsTest`: the tagged copy drawn on a candidate and on the
  probe, custom tags, a file's own tag kept, a repeat's further examples gone (rows and paragraphs), a row hidden when
  empty that ends on a dropped bullet drawn filled and empty, a row whose lines all go gone and the "or" between
  layouts with the layout not kept, a repeat's emptied last row trimmed off it, a part left out and removed leftovers gone; contacts out of what the model sees;
  the converter's fonts.
- `ReportTemplatesPage.test.tsx`, `ReportTemplateReviewPage.test.tsx`, `reportTemplates.test.ts`: the list and its
  actions, an upload followed to its fields and a refusal, a part's field and instruction kept at once, a confirm,
  Publish held and then done, bands out of order held, reading again with a hint, a failed reading; leftover lines kept,
  removed and removed all; a repeat's examples kept and confirmed; a part left out; level names saved.
- `ConfidentialReportIntegrationTest`, uploaded template: started in a published one, a part written at the top and
  one per role, one not asked dropped, no contact in the prompt, an edit kept as `you`, both in the created document,
  `ai_wrote_template_parts` set; a draft template refused at start, a deleted one at Create; a part relabelled after
  the start refuses Create once with the draft refreshed, then creates. `TemplateWrittenPartsTest`: parts placed per
  employer and role; an employer added above, a role written in above, a changed template's places.
  `TemplateReportFieldsTest`: the preview's and the report's fields.
- `ReportTemplatesIntegrationTest`: upload → read → confirm → publish → default → preview → delete; a file with its own
  tags; refusals; a member; reading again (being read, back to draft and Standard, confirmed parts kept); a new file;
  another workspace; an unreachable model.
- e2e `23-confidential-report.sh` 23.23–23.27: only what can be attached is kept, pinned at Create, and named gone once
  deleted; 23.13d the expiry a draft answers, 23.15a a preview with no converter, 23.32b a client seat refused one.
