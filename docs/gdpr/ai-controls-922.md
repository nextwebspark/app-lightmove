# GDPR: AI on people — switches and the demographics scope (#922)

The engineering half of #922, step 4 of epic #917. The other half is the DPIA and the Art. 22 write-up, which go
with #930 (step 7).

| Piece | Migration | Where |
|---|---|---|
| Per-workspace AI switches | V216 | Settings → Data & retention → AI on people |
| Gender and nationality behind their own API scope | V217 | `candidates.demographics:read` on API keys and AI apps |
| No AI-inferred gender or nationality, for anyone (#1468, counsel C1/C2) | V263 | the background call, the switches |
| Background recorded by hand, staff-only: local-national status, citizenship, gender (#1468) | V264 | the staff drawers, `…/background` |
| Behavioural scores drafted from notes and calls alone, each score's sources (#1469, part 1, counsel C5) | — | the assessment drafter |
| Every AI score and section confirmed by a person, and the AI decisions log (#1469, part 2, counsel C5) | V265 | the Assessment tab, `…/assessment/confirm`, `…/assessment/ai-decisions` |
| No AI shortlist or decline verdict (#1470, counsel C5) | — | `POST /api/v1/llm/shortlist` and its prompt removed |

## No AI shortlist or decline verdict (#1470)

Counsel names an AI verdict to shortlist or decline someone as the one high-risk AI use (C3, C5). The only one the
code held was `POST /api/v1/llm/shortlist`, a stateless smoke test nothing called; it is removed with its service,
its `recruiter-shortlist` prompt, its console entry and its budget. No AI output changes a candidate's status or
stage: a person makes every move, with an exit reason where the status asks for one ([dpia.md](dpia.md), UAE
addendum). The prompt's stored versions stay in the append-only registry, unlisted.

## No inferred gender or nationality (#1468)

Counsel's decisions C1 and C2 ([governance-decisions.md](governance-decisions.md)) removed both inferences for every
workspace, so they are no longer switches. Since #1468:

- The background call (`candidate-ai-enrich`) proposes years of experience and seniority only. Its prompt and schema
  carry no gender, and `CandidateAiEnricher` keeps nothing else the model answers.
- The nationality classifier (`candidate-nationality`), its prompt, its eval and `GET …/nationality-reading` are gone.
- `BackgroundField` has no `NATIONALITY` or `GENDER`, so nothing can flag either as the AI's. Nationality and gender
  are a person's own entry, typed or imported.
- The AI on people card's Learn more opens `uncava.com/docs/ai/how-uncava-uses-ai`, which says "It never guesses
  gender or nationality."

V263 switched `ai_infer_gender` and `ai_infer_nationality` off everywhere, then cleared every gender and nationality
still flagged in `ai_inferred_fields` (and its `ai_inferred_by` source) and every `ai_nationality_reading`, on the
person and on V91's frozen copy, bumping the person's `version`. A value a person typed, imported or confirmed stayed.
The switches go off first so the revision still serving during the deploy stops asking, and an answer in flight
waits on the workspace row and finds them off. The four columns stay, unread, until a later migration drops them.

### V264 sets Local national from a Gulf nationality a person typed (decided 2026-11-28)

V264 converts every held nationality to its ISO code, and where that code is one of the Gulf six it also sets Local
national: Emirati → UAE national, Saudi → KSA national, Kuwaiti, Qatari, Omani and Bahraini → Other GCC national.
The product owner decided this on 2026-11-28, on this reasoning:

- **It converts a person's own recorded statement, not an inference.** V263 had already cleared every nationality
  the AI left, so what V264 reads is only what someone typed, imported or confirmed. Nothing is guessed from a name, a
  photo or a profile.
- **It is flagged for counsel to confirm under C1/C2** ([governance-decisions.md](governance-decisions.md)): whether
  carrying a recorded citizenship over into a localisation status needs more than the recording did.
- **A dual national, or anyone it gets wrong, is corrected by hand** in the Background section, which records the
  change on the person's timeline like any other edit.

Going forward Local national is recorded by hand only: the drawer never sets it from Nationality, and the importer
does not derive it from a Nationality cell ([spreadsheet-import.md](../spreadsheet-import.md)).

## The switches

Each switch belongs to the workspace, not to a member. Changing one needs `WORKSPACE_MANAGE` (admins). Every change is
audited as `WORKSPACE_UPDATED` with `section=aiControls` and one `on`/`off` detail per switch that moved. Details hold
no names, as `AuditDetailKeysTest` requires. A save naming a removed switch is refused (`VALIDATION_FAILED`).

| Switch | Column | While it is off |
|---|---|---|
| Draft assessments with AI | `ai_draft_assessments` | Assess with AI is refused (`AI_ASSESSMENT_DISABLED`, 409); the drawer hides the button |
| AI-enrich on capture | `ai_enrich_automatically` | `CandidateAiEnrichWorker` runs nothing after a capture or a Find executives filing |

`CANDIDATE_AI_ENRICH_ON_CAPTURE` stays as the platform's kill-switch above the last one.

Existing assessment drafts are not cleared when Draft assessments goes off. They are a consultant's work in progress,
and every drafted value stays marked as the AI's until a person keeps, changes or clears it.

## Every AI score decided by a person (#1469, counsel C5)

An AI-drafted score or report section is adopted only by a person's decision on it: Review AI drafts lists each one with
what it rests on and asks for Keep, Change or Clear, with no default and no keep-all. A kept draft is named in the save's
`keep` and adopted as drafted, with its sources; a draft the save edits or empties is decided as changed or cleared.
Submit is refused while any draft is left undecided (`ASSESSMENT_UNCONFIRMED_SCORES`, 409), so no submit adopts the AI's
values wholesale. An insufficient-evidence mark is never a draft, so it never blocks. A re-run of Assess with AI rewrites only
what is still the AI's draft, never a value a person confirmed, changed or scored — and never refills one a person
cleared (`ai_declined`), which stays the person's to write.

Each decision is a row of `app_lm_candidate_assessment_ai_decision` (V265), written in the transaction that adopted the
value: the AI's score, text and sources, the prompt version that drafted it, what the person kept, who (an id, named at
read time) and when. It is staff-only (`GET …/assessment/ai-decisions`, `WORK_EXECUTE`) and counts kept or changed
against the drafting prompt version in the platform console. A client seat learns one thing of it: the report and its
dashboards say AI-assisted once a person has decided on any AI draft on the position (`ReportResponse.aiAssisted`).

Words applied to Motivation from a recorded call (Suggest changes) are the researcher's: they chose and could edit each
suggestion there, so the section is theirs; an AI draft it still held is logged as changed. An interview plan never
counts an unconfirmed AI score as evidence (`InterviewPlanService`).

### History: turning gender or nationality off cleared what the AI left

Until #1468, Infer gender and Infer nationality were switches too, and turning one off cleared that inference's
unconfirmed values in the same transaction (`InferredBackgroundEraser`), behind a confirmation that counted them
(`GET /workspace/ai-controls/inferred-background`). The audit event carried `genderCleared` and `nationalityCleared`
counts. V263 did the same clear once, for every workspace, and the code is gone.

### Defaults ⚖️

- Every workspace that existed before V216 keeps both switches **on**, so the release changed nothing for existing
  customers.
- A workspace founded from V216 until V279 started with both **off**, and keeps what it has.
- Every workspace founded since V279 starts with both **on**; an admin turns either off in Settings.
- The switches are **not** behind `DATA_PROTECTION_ENABLED`. They only reduce processing and depend on none of that
  flag's go-live steps. Data & retention is therefore reachable whatever the flag says; the retention, suppression and
  export cards still show only while it is on.

## The demographics scope

Background — local-national status, nationality (citizenship, an ISO code) and gender, every one recorded by the team
(V264) — leaves over `/api/v1/public/**` and MCP only for a key or an AI app holding `candidates.demographics:read`,
never implied by `candidates:read`. Without it `localNational`, `nationality` and `gender` are `null`. With it they are
read through `PersonBackgroundService.confirmedOf`, which sends a gender or nationality still flagged as the AI's
(`RetiredInference`) as `null`. Inside the product the same three are staff-only: off `CandidateResponse`, which a
client seat reads, and shown to a client only as the Diversity chapter's totals.

Existing keys and AI-app connections do not hold the new scope, so they stop receiving both fields. An admin who needs
them makes a key with the scope. The consent screen offers only the scopes an AI app registered with
(`OAuthConsentService`), so an app registered before V217 must register again before the scope can be ticked.

## DSAR "logic involved" text

`AiUse` (the subject access export's Art. 15(1)(h) text) says which switch governs the assessment draft, and that a
language model never proposes a nationality or a gender. `NATIONALITY` is gone: V263 left no reading to explain.

## Left for #930 and later ⚖️

- The DPIA ([dpia.md](dpia.md), draft for counsel) and the Art. 22 position: AI output is a draft and a consultant decides. That
  is already true on screen and stated in `AiUse.NO_SOLELY_AUTOMATED_DECISION`.
- `SuggestionJudge` and `SeatFit`, fixed rules with no model, pick which search hits Find executives files. They
  decide who is *added*, never who is rejected, but counsel should confirm that is not an automated decision about a
  person ([dpia.md](dpia.md) §4).
- Whether a nationality a person records needs a further Art. 9 condition (C2) stays counsel's; #1468 keeps it
  staff-only, aggregate-only in reports with every group holding a cell of 1 or 2 folded or held back, and behind
  its own scope outside.
- Whether V264's Local national, set from a Gulf nationality a person recorded, needs more than the recording did
  (C1/C2; see above).
