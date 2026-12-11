# GDPR: Uncava's standard privacy notice (V285)

Every person a firm holds was sourced, not asked, so the firm owes them an Art. 14 notice within a month or at first
contact, and every notice and outreach email must link to the firm's full privacy notice. Until now that link had to be
the firm's own page, and until it was saved no formal notice could go and an outreach email did not count as telling
anyone. Most firms on a trial have no such page.

The standard notice closes that gap. Each workspace gets a public page, written for executive search, in the firm's
name and filled from its own Settings. It is the firm's notice until the firm links its own. Workable, Teamtailor and
Jobylon do the same: each hosts a default candidate notice the customer can replace.

**Status: draft wording for counsel, switched off.** The text below was drafted to the Art. 13/14 checklist and the
ICO's guidance on the right to be informed. It is not legal advice. It goes live only with
`PRIVACY_STANDARD_NOTICE_ENABLED` (`lightmove.data-protection.standard-notice`, off by default), which should be turned
on once counsel has reviewed it (the checkpoints are at the end of this file).

**Switching it on is a decision with effects at once.** Every firm with a legal name and privacy contact and no link of
its own becomes ready for notices the moment it is on: its outreach starts marking people told under the current
edition, and a firm in a consent-mode jurisdiction becomes ready to send consent requests. Switching it off again stops
new tellings under it and closes the page; people already told keep the edition they were told under.

| Piece | Where |
|---|---|
| The public page | `/privacy-notice/:key` (`HostedPrivacyNoticePage`, `PrivacyNotice.dc.html`) |
| Its facts | `GET /api/v1/privacy/notices/{key}` (`HostedPrivacyNoticeService`), public, rate-limited |
| Its words | `apps/web/src/features/privacy/lib/hostedNoticeCopy.ts`, one edition at a time |
| Its editions | `apps/api/src/test/resources/standard-notice-editions.json`: each edition, its date and its words' fingerprint |
| Its switch | `PRIVACY_STANDARD_NOTICE_ENABLED`, off by default |
| The choice | Settings → Data & retention → Candidate privacy → **Privacy notice**: Uncava's standard notice, or your own |
| Its key | `app_lm_workspace.privacy_notice_key` (V285) |

## How it works

- **The key.** Each workspace has a random 32-hex `privacy_notice_key` (V285, unique). It is not the slug or the id,
  so the page tells nobody which firms use Uncava, and it opens nothing else. It is not a credential: the page is
  public by design, since everyone the firm emails may open it.
- **The firm's notice.** `CandidatePrivacySettings.noticeUrl()` is the firm's own link, the latest published version's
  link (#1474), or else, with the switch on, the standard notice's URL. `isReadyForNotices()` then needs only the legal
  name and the privacy contact, which a new workspace is given at founding (#1673). Formal notices can go, and the first
  outreach email counts as telling the person, from the first day. With the switch off there is no standard URL, and
  readiness needs the firm's own link as before.
- **The edition.** The standard text is versioned by Uncava (`StandardNoticeEdition.CURRENT`, `uncava-2026-12`).
  Everyone told under it records that edition as their `privacy_notice_version`, as a firm's own published version
  would. A change to the words in `hostedNoticeCopy.ts`, or to `AiDisclosure.SENTENCE` that it quotes, is a new
  edition, and the tests hold it to that: `hostedNoticeEdition.test.ts` fingerprints the text over every combination
  of settings and fails until the last entry of `standard-notice-editions.json` carries the new fingerprint, and
  `StandardNoticeEditionTest` fails until `StandardNoticeEdition` names that entry. Append an edition; never edit a
  published one.
- **Last updated.** The later of the edition's date and the firm's last save of its Candidate privacy or retention
  period. A save that changes nothing the page prints moves it too: it says when the firm last touched its settings,
  not when the words last changed.
- **The endpoint.** `GET /api/v1/privacy/notices/{key}` needs no session (`SecurityConfig`). A malformed key, a key
  that names no workspace and a deleted workspace's key all answer the same `NOT_FOUND`. It finds the workspace on
  `app_lm_workspace`, which carries no row-level security, then reads everything else inside `WorkspaceScope`.
  Rate limit: a privacy page's per-IP budget (`privacy-page-opens-per-minute`), and none per key: the key is printed in
  every email the firm sends, so a budget on it would let a few addresses hold the firm's notice shut for everyone.
  The answer may be cached for five minutes (`Cache-Control: public, max-age=300`). It is a page read in three
  queries: the workspace by its key, the Candidate privacy row (with its last change) and the retention choice.
- **Its own notice.** A firm that saves its own link stops using the standard one. The standard page then shows only
  "This notice has moved" and a link to the firm's own, so an older email's footer still lands somewhere true. Saving
  the link blank goes back to the standard notice. Once a version of the firm's own notice is published, the choice is
  locked, as its link already was.
- **What it reads.** Legal name (else the workspace's name), privacy contact, workspace mode (agency or company),
  jurisdiction, default lawful basis, Track consent and its purposes, how long consent for all roles lasts, and the
  retention period (`CandidateRetentionService.choiceOf`). Nothing about any person.

## The text, and the Art. 14 element each part answers

The firm speaks as controller ("we"). Uncava appears once, as a service provider and processor, and once in the foot
line. Bracketed parts vary with the firm's settings.

| Section | Art. 14 | What it says |
|---|---|---|
| Intro | — | "{Firm} finds and approaches experienced people for [senior roles our clients ask us to fill / senior roles in our organisation]. This notice explains what personal data we hold about people we may approach, or have approached, about a role; why we hold it; and the choices you have." |
| Who is responsible for your data | 14(1)(a), (b) | Controller is the firm; the law named for its jurisdiction ("and any other law that applies to you"); the privacy contact, "including to reach our data protection officer if we have appointed one"; with no contact, "reply to any email we have sent you". |
| What we hold about you | 14(1)(d) | Identity and career; contact details; notes, documents and assessments; pay and expectations where shared; citizenship, local-national status and gender only where relevant and lawful, never inferred by AI; emails, meetings and recorded-call transcripts; the record of their choices. |
| Where it comes from | 14(2)(f) | Public professional profiles, employer websites and published sources, professional data providers, referrals, the person. "Our first email to you says where your details came from." (the outreach footer's sentence, #924). |
| Why we use it | 14(1)(c) | Find and assess people for roles; contact them and record what was discussed; consider them for future roles; keep to their choices and legal obligations. |
| Our legal basis | 14(1)(c), 14(2)(b), (d) | The firm's default basis: legitimate interests (with the balancing summary and the right to object), consent (withdrawable), or contract. With Track consent on, the purposes it asks consent for. Legal obligation for the records the law requires. |
| Who sees it | 14(1)(e) | The team; the hiring company or hiring manager (only once agreed, with consent tracking); service providers, naming Uncava; courts, regulators and advisers. "We do not sell your personal data." |
| Transfers to other countries | 14(1)(f) | Providers outside the person's country, including the US; adequacy or standard contractual clauses; a copy on request. |
| How we use AI | 14(2)(g) | `AI_DISCLOSURE` word for word (#1481), plus: no decision with a legal or similarly significant effect is made by automated means alone. |
| How long we keep it | 14(2)(a) | While part of a search; reviewed after the firm's retention months untouched and on no open search, and deleted unless there is good reason; or, with retention set to never, until they ask. With consent tracking, kept-on-file consent lasts the firm's months and is asked again before it ends. Suppression is kept. |
| Your rights | 14(2)(c), (e) | Access, rectification, erasure, restriction, objection, portability, withdrawal of consent; how to ask; one month, normally free; the supervisory authority for the jurisdiction. |
| Changes to this notice | — | Reviewed from time to time; the date shows the last change; material changes are told. |
| Foot | — | "Version {edition} · Last updated {date}", and "{Firm} provides this notice through Uncava, the recruitment software it uses. How Uncava handles your details." (Uncava's own candidate notice, where `LEGAL_CANDIDATE_NOTICE_URL` is set). |

The 14(1)(c) purposes and the 14(2)(b) legitimate interests sit together under "Our legal basis", so a reader sees
the interest beside the right to object.

Laws and authorities named per jurisdiction (`LAW_OF`, `AUTHORITY_OF`):

| Jurisdiction | Law | Authority |
|---|---|---|
| EU | the EU GDPR | the authority where the person lives or works, or where the problem arose |
| UK | the UK GDPR and the Data Protection Act 2018 | the Information Commissioner's Office |
| UAE (onshore) | Federal Decree-Law No. 45 of 2021 | the UAE Data Office |
| DIFC | DIFC Law No. 5 of 2020 | the DIFC Commissioner of Data Protection |
| ADGM | the ADGM Data Protection Regulations 2021 | the ADGM Office of Data Protection |
| Saudi Arabia | the Personal Data Protection Law | the Saudi Data & AI Authority (SDAIA) |
| Qatar | Law No. 13 of 2016 | the National Data Privacy Office of the National Cyber Security Agency |
| Somewhere else, or not chosen | none named | the authority where the person lives |

## Checkpoints for counsel

1. **Legitimate interests outside the EU and UK.** The UAE PDPL and the Saudi PDPL treat legitimate interests more
   narrowly than the GDPR. A UAE workspace is already held in consent mode (#1479), and the basis paragraph is the
   firm's default basis, but counsel should confirm the wording for each Gulf jurisdiction, and whether a KSA firm needs
   consent mode too.
2. **The DPO line.** "including to reach our data protection officer if we have appointed one" avoids naming a DPO the
   firm may not have. Counsel may prefer a separate DPO field (Art. 14(1)(b)).
3. **The UK regulator's name.** The ICO is due to become the Information Commission under the Data (Use and Access)
   Act 2025. The text should change with it.
4. **Qatar's authority.** Confirm the current name of the competent office.
5. **Transfers.** The wording is generic (adequacy or SCCs, copy on request). Counsel should check it against
   `docs/gdpr/tia.md` and `subprocessors.md`, and whether the UK IDTA or addendum should be named.
6. **Recorded calls.** The notice says a recorded call's transcript and notes are held. Confirm whether the person must
   also be told at the start of the call itself, and in which jurisdictions.
7. **Retention.** The review rule is described rather than a fixed deletion date. Confirm this meets 14(2)(a)'s
   "criteria used to determine that period".
8. **Who answers for the text.** The firm is controller and the notice is published in its name. Uncava provides the
   template. The Terms or DPA should say the firm adopts the standard notice as its own while it uses it, and that
   Uncava does not give legal advice.
9. **Profiling.** The AI section says no solely automated decision with legal or similar effect. Confirm that AI
   assessments a person reviews are not "profiling" that needs more under Art. 14(2)(g).

## Not done here

- **Telling everyone automatically within a month** (simplification plan, phase 3) still waits on counsel's answer to
  whether a notice must go to people never contacted (B2).
- **A firm's own text edited in Uncava.** A firm either uses the standard notice or links its own; there is no editor.
- **Translations.** English only.
- **A frozen text per telling.** The edition fixes Uncava's words, but the facts filled in (name, contact, basis,
  periods) follow the firm's settings, whose audit names the fields that changed and not their values. The plan's
  "each content change publishes a new version" (simplification plan, phase 2) would snapshot those facts per version,
  so a consent proof names one exact text. Until then, the date a person was told plus the edition is the record.
