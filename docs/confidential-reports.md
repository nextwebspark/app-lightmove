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
| 3.1 | The Standard template, the Word renderer, Standard's branding in Settings (V257) | **Built** |
| 3.2 | Creating a report: sources, the review panel, Create into Documents, the Assessment card | Next |
| 3.3 | Documents attached at the end of the PDF | Later |
| 4 | Uploaded templates, mapped once by AI and confirmed by an admin | Later |

## The Word renderer (`core/docx`)

`DocxTemplateRenderer.render(template, TemplateFields, DocxProperties)` fills a `.docx`'s tags and rewrites its
properties. It works on the package's own XML (`DocxPackage`, read within `DocxFormatReader`'s bounds: 1,000 parts,
64 MB unpacked; parsed with no DTD, external entity or XInclude), so styles, numbering, shapes and fields such as page
numbers come through untouched. poi-tl was rejected in the spike: it cannot repeat a block spanning several table rows.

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
paragraph, or a cell ending on a table, gains an empty one. Each copy of a repeated row or paragraph loses Word's
paragraph ids and its bookmarks, and every drawing is given its own `docPr` id.

**Properties.** `docProps/core.xml` gets the report's title, subject and author, and the creation time; keywords,
description and category are cleared. `docProps/app.xml` loses the template's manager, hyperlink list and part
titles, and names the firm as the company. An earlier candidate's name or address in a template's properties does not
reach a client. Comments, tracked changes and image metadata in an uploaded template are step 4's sanitiser.

## The Standard template

It is kept as its XML parts under `apps/api/src/main/resources/confidentialreport/standard/`, so a change reads as a
diff. Edit the XML there directly; `StandardReportTemplate` zips the parts in memory. Calibri throughout (Carlito, its
metric twin, in the converter's PDF), A4, with a different first page:

- **Cover.** The first page's header has the logo and "Confidential". The body has "Confidential report", the
  candidate's name, "Candidate for {position}" and a short accent rule. The first page's footer has the business unit
  or client, the date, who prepared it, and a notice.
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

A part with nothing in it is left out of the values, so its section drops out of the document. English for now, from
that one class (plus `ReportWording`'s "Business unit" / "Client").

**Starting point.** `startingPoint(accent)` is the template still tagged, in the workspace's accent, without the credit
paragraph. An admin changes it in Word and, from step 4, uploads it as their own.

## Branding (Settings → Confidential report templates)

`app_lm_report_settings` (V257) has one row per workspace, written on the first save. Without a row, the defaults apply:

| Setting | Default | Notes |
|---|---|---|
| `accent_colour` | `#1F2A37` | `#RRGGBB`, upper case (CHECK) |
| `show_credit_line` | true | "Prepared with Uncava", on Standard's last page only |
| print logo | none | `print_logo_*`: storage key, type, the name it was uploaded under, size; all or none (CHECK) |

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

**Routes.** `REPORT_TEMPLATE_MANAGE` (V257, ADMIN) for every change; `PROJECT_BROWSE` (any staff member, never a pure
client) for reads:

| Route | Gate | Answers |
|---|---|---|
| `GET /api/v1/report-settings` | staff | the branding, `printLogo` or null, `workspaceLogo`, `pdfPreview` (the converter converts Word) |
| `PUT /api/v1/report-settings` | manage | `{accentColour, showCreditLine}`; `#` and case optional |
| `PUT /api/v1/report-settings/print-logo` | manage | multipart `file`, ≤ 2 MB |
| `DELETE /api/v1/report-settings/print-logo` | manage | back to the workspace logo |
| `GET /api/v1/report-settings/print-logo` | staff | the logo's bytes, `no-store` |
| `POST /api/v1/report-settings/preview?format=pdf\|docx` | manage | Standard on the fictional Alex Morgan (`SampleConfidentialReport`), prepared by the caller, in the branding on screen, saved or not |
| `GET /api/v1/report-templates/standard/starting-point` | manage | the tagged Word file |

**Previews.** A PDF preview spends `RateLimitGuard.checkDocumentPdfConversion`'s budget before anything is rendered,
then goes through the converter. With no converter configured, `pdfPreview` is false and the page downloads Word instead. A PDF asked for anyway
is `DOCUMENT_PDF_UNAVAILABLE`.

**Audit.** Every change is `REPORT_BRANDING_UPDATED`, with `kind` `colours`, `logoSet` or `logoRemoved`. Settings →
Security → Audit log, *Settings*, reads it.

**Errors.**

- `REPORT_LOGO_UNREADABLE`: not a PNG or JPEG.
- `REPORT_LOGO_TOO_LARGE`: over 2 MB; the page also refuses it before sending.
- `VALIDATION_FAILED` on `accentColour`.

**Screens.**

- `/settings/report-templates` lists Standard, built in, the default and ready. Its ⋯ has Branding and Download as a
  starting point.
- `/settings/report-templates/standard` is the branding page. A logo is kept the moment it is uploaded. The colours
  and the credit line wait for Save branding. The cover and last page are drawn small in the branding on screen
  (`StandardPreview`, on the `u-paper*` tokens, which stay white paper in dark mode). "Download full preview" saves the
  real document.
- The page warns below 4.5 : 1 contrast against white, and saving is still allowed.
- Upload and default templates come in step 4. Attach by default comes in step 3.3.

## Data protection

The settings row holds no personal data: no person and no account, since who changed it is in the audit trail. A
print logo is the firm's own, and a workspace purge removes it with everything under `ws/{id}/`. Previews are
generated on a fictional candidate and nothing is kept.

## Tests

- `DocxTemplateRendererTest` and `DocxPackageTest`: the tag rules above, repairs, pictures, properties, zip bounds.
- `StandardReportRendererTest`: a full report fills every section with nothing unresolved; a thin record drops what it
  has nothing for; the accent, the credit line, each logo kind, the starting point.
- `ReportSettingsIntegrationTest`: admin versus member versus client seat, the logo's storage lifecycle, refusals,
  previews with and without a converter.
- `StandardBrandingPage.test.tsx` and `ReportTemplatesPage.test.tsx`.
