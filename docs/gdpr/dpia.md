# Data protection impact assessment: the candidate database

_Draft for counsel (#930, #922, epic #917). Engineering facts read from the code on 2026-11-13; not legal advice. The
likelihood and severity scores are engineering's first estimate for counsel to revise._

## 1. Why a DPIA is required

Art. 35(3) and the EDPB criteria point the same way: the candidate database evaluates and scores people (AI
assessment drafts, rule-based ranking), holds attributes that can reveal ethnic origin (nationality, recorded by a
person; the AI no longer infers it, #1468), is built largely from data collected from third parties without the person's knowledge, is held at scale across many firms,
and is used to approach people in bulk. At least four criteria are met, so a DPIA is required before the processing
is scaled. This document covers the processing as a whole; §4 is the profiling chapter #922 asked for.

## 2. Systematic description

**Controllers and processor.** Each customer firm controls its own workspace; Uncava is its processor and controls
its own vendor cache ([ropa.md](ropa.md)).

**Data flows.**

```
Vendors (Bright Data, HarvestAPI, ContactOut) ─┐
Capture extension (name + profile URL) ────────┤
Spreadsheet import, manual entry ──────────────┼─► app_lm_person (one per workspace) ─► mapped to positions
Find executives / People Search (rules) ───────┘          │
                                                         ├─► Vertex AI: background (years, seniority), assessment draft,
                                                         │   call notes, openers (contacts redacted)
                                                         ├─► Outreach: Gmail / Graph / Nylas ─► replies read back
                                                         ├─► Notetaker: Recall.ai audio ─► transcript ─► notes
                                                         └─► Client seat (read-only report), CSV / API / MCP
```

**Scale.** One record per executive per workspace; the vendor cache is shared by every workspace for 30 days.

**Personal data.** [ropa.md](ropa.md) §2; every table in [retention-schedule.md](retention-schedule.md).

## 3. Necessity and proportionality

| Question | Answer from the product |
|---|---|
| Lawful basis | Legitimate interests for mapping, sourcing, outreach and the cache ([lia.md](lia.md)); a nationality a person records still needs its Art. 9 position ⚖️ |
| Minimisation | The extension sends a name and URL only; import shows the model headers only; models never see contacts, compensation or custom columns (`ContactRedaction`, `CandidateDossier`); contacts are looked up only on request |
| Accuracy | Every AI value is flagged in `ai_inferred_fields` until a consultant confirms or changes it; the drawer shows it as the AI's |
| Storage limitation | The firm's candidate period with admin review; fixed periods for system rows; the cache 30 days; the workspace purge ([retention-schedule.md](retention-schedule.md)) |
| Transparency | The subject access export explains each AI use (`AiUse`); the Art. 14 notice (#923) and the outreach footer with its opt-out (#924) are live: `DATA_PROTECTION_ENABLED` is on in production (confirmed 2026-12-11) |
| Rights | Access, erasure, restriction, objection with suppression, portability (the export's JSON) ([use-cases.md](use-cases.md)) |
| Processors | [subprocessors.md](subprocessors.md); transfers in [tia.md](tia.md) |

## 4. Profiling and automated decisions (#922)

| Use | What it does | Who decides | Controls |
|---|---|---|---|
| ~~Nationality reading~~ | removed (#1468, counsel C2): no model infers a nationality, origin or gender; V263 cleared every value and reading the AI had left | — | — |
| Years of experience, seniority (`AiUse.BACKGROUND`) | proposes a missing value; never a gender | a consultant confirms or changes it | never replaces a value already held |
| Assessment draft (`AiUse.ASSESSMENT_DRAFT`) | drafts evidence and 0–10 scores per competency; software computes the weighted total, in whole points | a consultant confirms, changes or clears each drafted score and section on its own, and the assessment cannot be submitted while one is unconfirmed (C5, #1469); each decision is logged beside the AI's draft, staff-only (V265); behavioural scores, working style and motivation are drafted only from notes and recorded calls, never from a career history, and otherwise marked insufficient evidence (C5, #1469); a technical score from career alone is held between 3 and 7; each drafted value lists its sources | `ai_draft_assessments`; refused for a restricted person |
| ~~Shortlist or decline verdict~~ | removed (#1470, counsel C5): `POST /api/v1/llm/shortlist`, a stateless demo nothing called, and its `recruiter-shortlist` prompt are gone; no model output shortlists, declines or moves anyone | — | — |
| Confidential report (`AiUse.REPORT_CV_FACTS`, `AiUse.REPORT_NARRATIVE`, `AiUse.REPORT_TEMPLATE_PARTS`) | copies a CV's career, education and languages, each item checked word for word; drafts the evaluation parts nobody wrote, and the parts a firm's own template asks for, each part citing passages found in the material | the consultant edits every value, picks wherever the record and a call disagree, and creates the report | `ai_draft_assessments`; refused for a restricted person; contacts and the package on file never sent, and a written part stating a sensitive attribute or a figure of pay is dropped (`SensitiveAsks`); nationality only from the record, never an AI reading |
| Find executives ranking (`SuggestionJudge`, `SeatFit`) | fixed rules choose which search hits are filed as suggestions | a consultant decides whom to approach | no model ranks people; the brief becomes search words (`SearchWordsDrafter`) |
| Diversity chapter of the report (`DiversityReporter`) | counts local-national status, citizenship and gender per position, in aggregate only | — | counts only values a person recorded (#1468, V264); any group with a cell of 1 or 2 folds into "Other / fewer than 3" or is held back before it leaves the server, every total counts shown cells only, a named disclosure carries no background, and pay by local-national status is staff-only; a client seat reads the report |

**Art. 22.** No use produces a decision with legal or similarly significant effect without a human: every output is a
draft a consultant reviews (`AiUse.NO_SOLELY_AUTOMATED_DECISION`), and no AI shortlist or decline verdict exists
(#1470; see the UAE addendum). Whether the rule-based ranking is an automated
decision about the people it leaves out is open ⚖️: it decides who is added, never who is rejected, and the consultant
can search again.

**Art. 9.** A nationality group can reveal ethnic origin. Counsel decided (C2) that no model infers it, for anyone;
#1468 removed the inference. Since V264 a nationality is citizenship and local-national status its own field, both
recorded by the team only, staff-only on a profile, behind `candidates.demographics:read` outside, and in reports in
aggregate only, every group with a cell of 1 or 2 folded into "Other / fewer than 3" or held back so no individual is
identifiable.

## 5. Risks and measures

Likelihood and severity: L(ow), M(edium), H(igh). Residual risk assumes the measures marked *planned* ship.

| # | Risk to people | L | S | Measures in place | Planned | Residual |
|---|---|---|---|---|---|---|
| R1 | Collected without being told (Art. 14) | H | M | subject access export; erasure and objection; #923 notice; #924 footer (the first email tells them) | #1267 consent phases | L |
| R2 | Nationality reveals ethnic origin; discrimination in selection | M | H | no AI inference (#1468), past values cleared (V263); only a person records it; diversity report counts recorded values only | aggregate-only display (#1468) | L |
| R3 | Inaccurate AI value treated as fact | M | M | flags until confirmed; correction; export shows the logic | — | L |
| R4 | A scored assessment unfairly excludes someone | L | H | every AI score and section confirmed by a person, one at a time, before submit, and the draft kept beside the decision (C5, V265); total computed by software; no behaviour scored from a career history, enforced by the server (C5); inferred technical scores capped; every drafted value names its sources | Art. 22 position ⚖️ | L |
| R5 | Unwanted bulk outreach; objection ignored | M | M | do not contact, restriction and suppression stop sends; #924 footer opt-out and one-click `List-Unsubscribe` (not from Microsoft mailboxes) | — | L |
| R6 | A person objects to Uncava but stays in other workspaces | M | M | erasure removes the shared cache entry | the request procedure; cross-workspace suppression (#920) ⚖️ | M |
| R7 | Cross-tenant disclosure | L | H | per-query workspace filter; forced row-level security; tests | — | L |
| R8 | Uncava staff read tenant data directly | M | H | audit trail for app actions | remove standing grants, break-glass access (data-protection-plan 1.1); Data Access audit logs (1.2) | L |
| R9 | US transfer; government access | M | M | encryption in transit and at rest; contacts redacted from model input | mechanisms and TIA ([tia.md](tia.md)); Vertex pinned (#925) | M ⚖️ |
| R10 | Data lost or kept too long | M | M | retention review; system sweeps; workspace purge | backups and PITR on; `RETENTION_ENABLED` on after sign-off | L |
| R11 | A breach goes unnoticed | M | H | lockout, rate limits, ERROR/5xx alerts | audit-event alerts; [breach-runbook.md](breach-runbook.md) | M |
| R12 | Personal data in logs outlives an erasure | M | L | `PersonalDataLogMasker`; ids-only audit; 30-day logs | the `?q=` request-log decision ⚖️ (#927) | L |
| R13 | Client representative reads staff-only data | L | M | client seats never receive notes, documents, tasks, assessments, AI readings or contacts | hide restricted people from client seats ⚖️ (#920) | L |
| R14 | A dashboard chart singles out a person in a small group, or states an AI guess as fact | L | M | library queries only, no free-form builder; gender counted from researcher-recorded values only, and a level suppressed server-side when under 3 are recorded or any gender in it counts 1 or 2; workspace charts seat-gated; no nationality chart; staff only ([custom-dashboards.md](../custom-dashboards.md)) | — | L |

## UAE addendum (PDPL Art. 18, DIFC Regulation 10)

_For counsel (C4). Engineering facts read from the code on 2026-11-29; not legal advice._ Both provisions concern
decisions a system makes about a person without a human, and AI systems that process personal data. What the product
does:

- **No AI shortlist or decline verdict exists.** The only one there was, `POST /api/v1/llm/shortlist` (a stateless
  demo that read no workspace data and that nothing called), is removed with its prompt (#1470). Counsel named that
  verdict as the one high-risk AI use (C3, C5).
- **No AI output changes a pipeline stage.** A candidate leaves the process only when a person changes their status:
  `PATCH /api/v1/projects/{projectId}/candidates/{candidateId}` (`WORK_EXECUTE`), through
  `CandidateService.changeStatus`. A status out of the process that offers exit reasons refuses the move without one
  (`CandidateExitReasons`, `EXIT_REASON_REQUIRED`), and every move is audited `CANDIDATE_UPDATED` with who, when,
  the new status and the exit reason. The assistant only proposes a status or stage change; it applies when the
  consultant confirms it under the answer, giving the reason. A change over the public API or MCP acts as the person
  who owns the key (or a workspace key's named service account), needs the same reason, and is refused until a
  workspace admin allows external changes.
- **Any future verdict is a draft a named person signs off.** If a shortlist or decline recommendation is ever
  built, it is stored as a draft, changes nothing by itself, and takes effect only when a named person signs it off,
  logged with who and when; never automatic (C5). It would be a new `AiUse` and a new row in §4: a new prompt fails
  `AiLogicCatalogTest` until it is explained.
- **The rule-based ranking only adds people (C3).** `SuggestionJudge` and `SeatFit` are fixed rules with no model.
  They choose which search hits Find executives files as suggestions, reject no one, and a consultant decides whom
  to approach.

The C5 controls, by the change that built each:

| Control | Built |
|---|---|
| No AI inference of nationality or gender; background is recorded by a person only | #1564, #1569 |
| Behavioural scores drafted only from notes and recorded calls; each drafted value names its sources | #1567 |
| Every AI-drafted score confirmed separately by a person; the assessment cannot be submitted until each is | #1576 |
| A log of the draft against what the person submitted | #1576 |
| An AI-assisted label on what the AI drafted | #1576 |
| No AI shortlist or decline verdict | #1573 |
| Every privacy email and the privacy page say how AI is used and that a person decides (draft wording) | #1481 |

Left for counsel ⚖️ (C4): whether Regulation 10's high-risk status applies, a recognised certification scheme, and
an Autonomous Systems Officer.

## 6. Consultation and sign-off

- **Data subjects' views (Art. 35(9)):** [whether and how to seek them ⚖️].
- **DPO advice:** [the DPO's view, once the DPO decision is made; see governance-decisions.md].
- **Prior consultation (Art. 36):** required only if a high residual risk remains. R2, R6, R9 and R11 stay Medium on
  this draft; counsel decides whether any is high ⚖️.
- **Review:** on any new AI use (a new prompt fails `AiLogicCatalogTest` until it is explained), a new sub-processor,
  or once a year.

| Version | Date | By | Sign-off |
|---|---|---|---|
| Draft 1 | 2026-11-13 | engineering | [counsel] |
| Draft 2 | 2026-11-29 | engineering: UAE addendum; §4 records the shortlist verdict's removal (#1470) | [counsel] |
