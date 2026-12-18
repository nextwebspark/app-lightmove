# Glossary — the words on screen

The code, routes, API and tables keep their own names (`project`, `client`, `triage`, `lightmove`).
This page is about what a user reads.

**The rule: a mockup's wording wins.** `uncava-design/*.dc.html` is the source of truth for every
screen. Where a mockup still says a word this page would avoid, the screen says it too until the mockup
changes. Copy no mockup draws — toasts, errors, banners, empty states — follows this page.

## Words we use

| Say | For | Not |
|---|---|---|
| **Uncava** | the product | LightMove |
| **Position** | a project: one open role, end to end | project (mandate where a mockup says it) |
| **Business unit** / **Client** | who a position is for — in-house / agency | a literal either way: `useWorkspaceVocabulary().unit` |
| **Hiring manager** / **Client contact** | the people there who read the work | a literal either way: `useWorkspaceVocabulary().contact` |
| **Company** / **Agency** | the workspace's own firm, as an email signature names it — in-house / agency | a literal either way: `useWorkspaceVocabulary().ownFirm` |
| **Executive** | a person mapped at a company on a position | — |
| **Candidate** | the same person on the workspace's Candidates page | — |
| **Background** | an executive's local-national status, nationality and gender, as the team recorded them — staff-only, never on a profile a client contact reads, counted only as report totals | demographics, diversity data |
| **Local national** | whether an executive counts towards a Gulf localisation quota: Not confirmed, UAE national, KSA national, Other GCC national, Not a local national; Not confirmed is counted on neither side | Emirati, Saudi, GCC flag, expat |
| **Nationality** | citizenship, by country — never where someone lives, and never an origin group | Western expat, South Asian, Arab expat |
| **Other / fewer than 3** | the Diversity chapter's folded row: every group too small to show alone, so no individual is identifiable | Other, small groups |
| **Held back so no one is identifiable** | a report figure the server does not send: a group with 1 or 2 of a kind, even folded, counted only as a headcount | suppressed, hidden, redacted |
| **AI draft** | an assessment score or section the AI wrote that nobody has kept, changed or cleared yet; each is decided in **Review AI drafts**, and Submit assessment waits until none is left (#1469) | AI-suggested, sparkle, Confirm |
| **AI-assisted** | the report footer's line once the team has confirmed, changed or cleared an AI draft on the position; hovering or focusing it says how | AI-generated, made by AI |
| **Universe** | the companies a position has taken from the market (In universe / Shortlisted / Declined) | triage |
| **Out of process** | a status that takes whoever holds it out of the search — not interested, screened out, declined offer — whatever stage it sits under | terminal, dead |
| **Reason** (for leaving the process) | why someone left a position at an out-of-process status (Not interested, Withdrew, Client rejected…), picked from the workspace's own list; staff-only | rejection reason, disposition, archive reason |
| **Out of process** (the board's band) | the band under the Pipeline board's columns: everyone at a status out of process, under the stage their way out sits in | Inactive, archived, declined (for people) |
| **Way out** | one of a stage's statuses out of process (Not interested, Unresponsive, Withdrew…): the first field of the dialog that asks why someone left — "Choose a way out", "Moving them out of process at Approach." | exit status, closing status |
| **Recently approached** | the amber note before an email, a sequence or an add: who on the team already reached the person (an email, a reply, a sequence, a logged call, LinkedIn, WhatsApp or meeting), when, and for which position, and where else they are in process. A call that got No answer or a Wrong number reached nobody and is left out | conflict, duplicate, already contacted, ownership |
| **Last call** | the newest call anyone on the team logged with the person, on any position: the day, how it went and who | last contact, last touch |
| **Conversation** | everything with one executive on one position on the Outreach page: emails both ways, run events, notes, meetings | thread, inbox |
| **Filter** / **Add filter** / **Clear all** | a grid's toolbar button beside the search, its panel's "add one on any column", and the one place every filter in force is cleared; a column header's own menu says **Filter by** | Advanced filter, a Clear all in a column header |
| **To do** | the Outreach page's filter of the people waiting on someone; its groups are Needs reply, Follow-ups, Before first email and Delivery problems | Action queue, Needs action, inbox |
| **Working hours** | the days and hours a consultant works, which a booking link offers times inside (Outlook's own, theirs, or the workspace's) | availability window, office hours |
| **Time zone** / **Date format** / **Time format** | Settings → General's Date & time (the workspace's) and Settings → Profile's (a person's own) | timezone setting, locale, region |
| **Automatic** | a person's time zone following their device, the first option of Profile's Timezone picker | auto-detect, device default |
| **Default time zone** | the workspace's zone on General: a member's until their device is known, and workspace emails' | workspace time zone, company zone |
| **Workspace default** | a person's date or time format left to the workspace, the first option of those Profile pickers | inherit, follow, auto |
| **Reset to standard** | putting the country's zone and the standard formats (04 Dec 2026, 24-hour) back on General | defaults, restore |
| **Email signature** | what closes an email a consultant sends from Uncava, one of their own kept in Settings → Email signature, the default ticked in the composer | footer, sign-off |
| **Email template** | a saved email or reply a consultant applies in the composer, kept in Settings → Email templates, personal or shared with the workspace — never Settings → Templates, which is the position brief library | snippet, canned reply, saved reply, role template |
| **Variable** | a `{{firstName}}` in a sequence step or an email template, filled in for each executive when the email is written, inserted from the same Insert bar in both; in an email to one person it reads as their value, in a chip | token, merge field, placeholder |
| **Confidential report** | the document a firm sends its client on one candidate for one position, laid out in a Word template; Settings → **Confidential report templates** holds the templates | candidate report, dossier, write-up |
| **Standard** | the confidential report template every workspace has built in, branded in Settings — never "default" alone, which is whichever template new reports start in | built-in template, Uncava template |
| **Sub-processor** / **Sub-processor change** | an outside provider Uncava uses to handle a workspace's data, and one Uncava announces 30 days before it starts (Settings → Data & retention, Platform → Sub-processors); **Object…** / **Send objection** is an admin's answer | subprocessor, vendor, supplier, third party |
| **Single sign-on (SSO)** | signing in through the organisation's own identity provider, from "Continue with SSO" on the sign-in screen; until it ships every address is told "We couldn't find an SSO account for that email" | SAML login, enterprise login, IdP |
| **Home** | the page after sign-in, the same for every staff member: Needs your attention, Today and Your positions; a client's Home is the positions shared with them | dashboard, landing page, My work |
| **Needs your attention** | Home's one list of what is owed now, most urgent first: overdue tasks, replies, delivery problems, then what is due today (later tasks stay on My tasks); executives waiting in outreach and the person's own tasks; Mine or, for a lead, Team | Needs you, inbox, action queue, feed |
| **Positions** | the one list of positions: every one for an admin, the ones a person is on for anyone else | My positions, All positions, projects |
| **Start page** | where Uncava opens in a workspace on a sign-in or when opened without a link: Home, Positions, Candidates, Tasks, one of your dashboards, or a position on a chosen tab; set in Settings → Profile | landing page, default view, homepage |
| **Fallback** | what a variable says for an executive with no value, written after a bar: `{{firstName\|there}}` | default value |
| **Daily email limit** | the most one mailbox sends through Uncava in a day | quota |
| **Synced email** | a reply read back from the consultant's own mailbox, as the history tags it | imported, fetched |
| **Ranking** | the Dashboard's staff-only chapter ordering a position's assessed candidates by their assessment total | leaderboard, score table |
| **Agreed baseline** | the brief's own technical share and competency weights, which the ranking starts from | default weights |
| **Exploration scenario** | the one shared what-if weighting a position keeps beside the baseline; it never changes the brief | simulation, model |
| **Not assessed** | a candidate on the position with no score against a current competency | unranked, zero |
| **Archive** / **Restore** | putting a position or a business unit away, hidden from every list and picker, and bringing it back; nothing is deleted | delete, close |
| **Uncava support** | who switches on a feature a workspace cannot | "this deployment" |
| **Audit log** | the workspace's record of sign-ins, member and access changes, exports and downloads, settings, API keys and AI apps, and outreach, in Settings → Security for an admin | activity log, events |
| **Suppression list** | the people a workspace may not add again — erased at their request, objecting to being processed, or entered by an admin — recognised by LinkedIn profile or email, in Settings for an admin | blocklist, blacklist, do-not-add list |
| **Privacy notice** | the email Uncava sends in the firm's name telling a candidate it holds their details, where they came from and how to object or ask for a copy, from the Candidates drawer or a selection | GDPR email, Art. 14 notice, data notice |
| **Notified** / **Not notified** | whether a candidate was told the firm holds their details — by a privacy notice, their first outreach email, or a colleague marking it by hand; Not notified is also a Candidates Filter → Show choice for people held over a month and never told | informed, aware, Art. 14 status |
| **Lawful basis** | why the firm may hold a candidate's details — Legitimate interest, Consent or Contract — the default the firm sets on Candidate privacy; recording a consent answer never changes it | legal basis, processing ground |
| **Candidate privacy** | Settings → Data & retention's card naming the firm as controller: its legal name, privacy contact, privacy notice (Uncava's standard notice where the deployment offers it, or its own link), Track consent and how long consent for all roles lasts | controller settings, GDPR settings |
| **Track consent** | Candidate privacy's one switch: on, each candidate carries one consent answer, recorded with its proof. Off until the firm's details are saved; turned off, every consent chip, mark and filter goes and the answers recorded are kept | consent mode, Mode, Notices and consent requests |
| **Yes · all roles** / **Yes · this role only** / **No consent yet** / **Declined** | the four answers the consent popup records, none pre-selected: contact them about any role and show them to each role's client; about this one role and its client only; nothing on record; and their objection, which stops contact on every position, hides them from every client and never ends (only an admin undoes it, from the suppression list). Outside a position **Yes · only some roles** ticks the positions it covers. A yes to this role only or some roles ends a yes for all roles, as on their own page. No consent yet chosen after a yes means it was recorded by mistake, and says why; a withdrawal is recorded as Declined | Given, Withdrawn, Expired, opt-in, purpose |
| **All roles** / **This role** | the two yeses in short (the drawer's consent button, the Details rail, the Outreach chip, the Consent filter). All roles lives on the person and lasts the firm's 12, 24 or 36 months (24 by default) from their latest yes; **Renew** records a fresh one. This role lives on one position, while it is open and 12 months after it closes, and covers showing them to its business unit or client. A fresh yes never shortens an end date. The candidate's email and page say "this role and future roles" and "this role only" | keep on file, talent pool, considered for, consent for a position, mandate consent, share consent, Ask to share |
| **Notice version** | which notice a person was told under: the standard notice's edition, or for the firm's own link the day it was saved (a second change that day adds -2); every telling and every answer records the one in force | notice revision, policy version |
| **Consent · all roles** / **Consent · 1 role** / **Consent · {n} roles** / **No consent** / **Declined** | the consent chip in the Candidates drawer's header, before Do not contact: a person's answers added up (Declined over all roles over named roles), counting the roles a yes covers so a long title never pushes Do not contact to a second line (the tooltip and the popup name them, a role the viewer isn't on only counted); **No consent · asked {date}** while an email ask waits, **Ended {date}** once a yes for all roles ran out unanswered. It opens the consent popup, and its tooltip says how long the answer lasts and what the proof holds | consent standing, consent status, RAG status |
| **Consent mark** | the ring that stands for an answer where words don't fit: full (all roles), half (this role), empty (no consent yet), struck red (declined). On a Pipeline card beside the client-visible eye, each Positions-tab card and each "Also on" position; its tooltip says the answer, how and when, and a click opens the consent popup | badge, dot, traffic light, No consent to share, Consent given |
| **Proof** / **See proof** | what a recorded answer rests on: a note on the person's Notes tab, written in the consent popup with the usual note composer (how it happened, When it happened, their words, a picture, up to 10 files), tagged Consent and locked while the answer stands. Its pictures and files are also kept under Documents as Consent evidence. An answer confirmed on the privacy page is its own proof, with no note | evidence, consent log, attachment |
| **Consent** (column and filter) | the Candidates column drawing each person's chip, and its one filter: All roles · Named roles only · No consent yet · Asked, waiting · Declined | Valid consent, consent in force, active consent |
| **Reminder email** | the email Uncava sends once, 30 days before a yes for all roles ends, with Yes, keep me and Let it end; silence lets it end, and nothing else changes. Its words are Uncava's | renewal email, reconsent email, renewal template |
| **Jurisdiction** | where the firm is regulated, on Candidate privacy: United Arab Emirates (onshore), the DIFC or ADGM, the EU, the UK, Saudi Arabia, Qatar, or Somewhere else. A UAE one keeps Track consent on | region, regime, legal territory |
| **Privacy footer** | the fixed lines every outreach email ends with: the firm, where the details came from, its privacy notice and Stop emails from us | unsubscribe footer, legal footer |
| **Hidden from {client}** | a Pipeline card whose person declined (or withdrew) or whose processing is restricted: no client sees them, whatever the switch says; a Declined hides them on every position | blocked, suppressed |
| **Do not contact** | the drawer's red pill. While data protection is on it records the candidate's objection, as their stop link and a Declined in the consent popup do: every sequence stops, they join the suppression list, and only an admin lifts it there; otherwise the team's own flag | DNC, blocklisted |
| **Opted out** | a candidate used an email's Stop emails from us, or their mail app's Unsubscribe: every sequence stopped, do not contact set, and on the suppression list | unsubscribed |
| **Privacy page** | the public page a privacy notice links to, where a candidate objects, asks for a copy or deletion, or confirms a consent answer | data portal, preference centre |
| **Consent request** | the email Uncava sends in the firm's name asking a candidate about one role, with equal buttons, broadest first and none pre-selected: Yes – this role and future roles · Yes – this role only · No – please don't contact me (about future roles alone, as a selection asks: Yes – keep me for future roles · No – please don't contact me). Each opens their privacy page showing "You chose: …", one Confirm and Change my answer; opening a link records nothing, and no answer in 30 days changes nothing | consent email, opt-in request, GDPR consent |
| **Ask by email** / **Ask for consent** | sending a consent request: Ask by email from the consent popup for one person, Ask for consent from a selection | request consent |
| **Record their answer** / **Record consent** | opening the consent popup from a no-consent warning (Add to position, a CV's upload tray) or the UAE visibility prompt | Record an answer, log consent |
| **Asked, waiting** / **Lapsed** / **Ended** | an email ask with no answer yet; one nobody answered in 30 days, back to No consent yet; a yes for all roles past its end with no answer to the reminder, grey from that day with nothing deleted | pending, expired, revoked |
| **Consent register** | the CSV of every consent answer — who recorded it, how and when, and what kind of proof holds it, never the note's words — from Settings or a position's menu; never a contact detail | consent log, GDPR export |
| **Change your answer** / **Withdraw** | a candidate changing a yes on the page a confirmation email links to: narrowing it to this role only, or No, which records their objection; as easy as giving it, and asked once more. A withdrawal told to the team is recorded as Declined | revoke, opt out |
| **Export personal data** | an admin's one zip of everything held on a person, to answer their request for a copy of it (subject access), from the Candidates drawer's ⋯ | DSAR, SAR, subject access request export |
| **Their request** / **Your reference** / **Received on** | the request an export or a deletion answers, as the admin logs it in the dialog: the firm's own reference (never the person's name) and the day it arrived; both go on the audit line | ticket, case number, DSAR ID |
| **Confirmation letter** | the letter, in the firm's name, telling a person their data was deleted, offered once after Delete person permanently: Download letter or Copy as text, kept nowhere | certificate, receipt, deletion proof |
| **Two-factor authentication** | a code from an authenticator app asked for after the password, turned on in Settings → Security | MFA, 2FA, TOTP, OTP |
| **Authenticator app** | the phone app that shows the six-digit code | token, device |
| **Setup key** | the secret typed into an authenticator app instead of scanning the QR code | seed, secret |
| **Recovery code** | one of ten single-use codes that sign in when the phone is lost | backup code, scratch code |
| **Fits the role** / **Doesn't fit the role** | Find executives' verdict on someone found: their current title holds the search's words at the levels searched, or it does not (with why) | qualified, matched, holds the seat |
| **Title not on record** | someone Find executives found at a company with no current title on record, whom no free check reached | no title, unknown |
| **Live profiles** / **Profile index** | Find executives' two sources, in *How we searched*: today's titles bought a profile at a time, and who works where, searched cheaply | the vendors' names |
| **Strong** / **Good** / **Possible** | how well someone who fits the role fits it, from their score | score, rank, rating |
| **Connected** / **Left voicemail** / **No answer** / **Wrong number**; **Sent a message** / **They replied** | how a logged call, or a logged WhatsApp, went: the sequence call step's own words. An outcome that is not the note kind's own is refused with "That outcome doesn't fit this kind of note" | disposition, status, result, call result |
| **Not now** / **Done** / **N more to log** / **Fix number** | the log-it tray's words: a card set aside unlogged, one closed after Wrong number, the cards folded under the newest, and the way to Edit contact details after a wrong number | dismiss, skip, snooze, queue |
| **Call logged** / **WhatsApp logged** | the toast once a log that says how it went is saved (from the tray or the composer); "Call logged · Wrong number" for that outcome | note saved, call saved |
| **12d** | a trial's days left, where a phone has room for nothing longer (the topbar chip; its spoken name is "Trial · 12 days left") | — |
| **Platform** | the area only Uncava's own staff reach, from the avatar menu: what every workspace shares. Its header reads **Uncava platform** · Staff only | admin console, back office, super admin |
| **Confirm it's you** | the dialog asking a super admin for a fresh two-factor code before a high-impact platform act (a variable change, Put live, Roll back) | step-up, sudo, re-authenticate |
| **Back to workspace** | the platform rail's way out, to the workspace the session is in | exit, close console |
| **Put live** / **Roll back** / **Version** / **Shipped** / **Edited** / **Try it** | Platform → Prompts: making a version of a prompt the one every workspace runs on, going back to an earlier one, one saved text with its model and settings, a version a release brought, a version saved in the console, and one run on a fictional input | promote, deploy, production, revert, bundled, playground |
| **Variables** / **Default** / **Changed** / **Reset to default** | Platform → Variables: a value the application runs on that Uncava's staff change without a release. The default is what the release shipped; Changed marks one that differs from it; a reset puts the default back. Never the `{{firstName}}` kind of Variable, which is an email's | settings, config, flags, override |
| **Wording** / **Draft** / **Publish** / **Release** / **Shipped text** / **Shipped text changed** / **Edit set aside** | Platform → Wording: the English people read on screens, in emails and in reports, reworded by Uncava's staff without a release. A draft is a saved edit nobody else reads; publishing makes every draft the next numbered release, which serves at once; Roll back and Put live move between releases. The shipped text is what the release brought; Shipped text changed marks an edit a release changed the text under, still serving; Edit set aside marks one that can no longer be filled in, so the shipped text serves | copy, strings, translations, i18n, CMS, deploy, override |
| **Evals** / **Dataset** / **Case** / **Dev** / **Holdout** / **Synthetic** | Platform → Evals: scoring one version of a prompt against another. A dataset is one prompt's set of cases; a case is one fictional input with what a careful reader expects of the answer; dev cases are for working on a prompt and holdout cases are kept back for the check before a version goes live. Every case is synthetic, and a case is retired, never edited or deleted | test set, golden set, sample, example, real data |
| **Run** / **Candidate** / **Against** / **Check** / **No worse** / **Regressed** | a run has a candidate version and the one it is measured against (the live version unless another is chosen) answer the same cases; a check is one rule every answer is held to, shown as the share of answers that pass; a finished run is No worse or Regressed, and a changed case is a Regression or Better. A run that was cancelled or stopped "gives no result" | job, experiment, baseline (on screen), scorer, pass / fail, gate |
| **Rubric** / **Criterion** / **Judged criteria** / **The judge** / **Counts** / **Shown only** / **Label pairs** / **No result** | a dataset's rubric is the criteria the judge compares two answers on; the judge picks the better answer of a pair on each criterion, or a tie, and a run counts the pairs each version won. Judged criteria count toward a run's result only while the judge agrees with a person's labels; otherwise they are shown only. Label pairs is where a person picks A better, Tie or B better; "the person" is whoever labelled. A finished run nothing counted on has No result | LLM-as-judge, grader, score (for a judged criterion), calibration, ground truth, win rate, blind test |
| **Migration** / **Sandbox** / **Bundle** / **Check** / **Problem** | Platform → Migrations: a firm's data brought in from another system by Uncava's staff. The sandbox is the workspace beside the firm's that a dry run fills and the firm reviews; a bundle is an extractor's export (.zip); the check reads it before anything is loaded, and a problem names a file, line, record and field, never a value | import, sync, test workspace, staging, error |

## In other languages

The words each language uses for the terms above (`docs/translation-style.md` for how to write it). A term not listed
here is decided once, by the translation that first needs it, and added here in the same change.

| Say | Deutsch | Français |
|---|---|---|
| Position | Position | poste |
| Business unit | Geschäftsbereich | unité opérationnelle |
| Client (agency) | Mandant | client |
| Hiring manager | einstellende Führungskraft | responsable du recrutement |
| Client contact | Ansprechperson beim Mandanten | contact client |
| Company / Agency (the workspace's own firm) | Unternehmen / Personalberatung | entreprise / cabinet |
| Executive | Führungskraft | cadre dirigeant |
| Candidate | Kandidat, Kandidaten | candidat, candidats |
| Workspace | Workspace | espace de travail |
| Member | Mitglied | membre |
| Lead / Researcher (a position's seats) | Lead / Research | responsable / chargé de recherche |
| Universe | Universum | univers |
| Shortlisted / Declined | Shortlist / Abgelehnt | présélectionné / écarté |
| Out of process | Aus dem Prozess | hors processus |
| Stage / Status | Phase / Status | étape / statut |
| Recently approached | Kürzlich angesprochen | récemment approché |
| Conversation | Konversation | conversation |
| Working hours | Arbeitszeiten | horaires de travail |
| Time zone / Date format / Time format | Zeitzone / Datumsformat / Zeitformat | fuseau horaire / format de date / format d’heure |
| Workspace default | Workspace-Standard | par défaut de l’espace de travail |
| Email signature / Email template | E-Mail-Signatur / E-Mail-Vorlage | signature d’e-mail / modèle d’e-mail |
| Confidential report | vertraulicher Bericht | rapport confidentiel |
| Standard (the built-in template) | Standard | Standard |
| Consent | Einwilligung | consentement |
| Privacy notice | Datenschutzhinweis | avis de confidentialité |
| Sub-processor | Unterauftragsverarbeiter | sous-traitant ultérieur |
| AI draft | KI-Entwurf | brouillon IA |
| Two-factor authentication | Zwei-Faktor-Authentifizierung | authentification à deux facteurs |
| Sign in | Anmelden | Se connecter |
| Report a translation problem | Übersetzungsfehler melden | Signaler un problème de traduction |

## Never on screen

- A vendor or infrastructure name the user did not choose: Nylas, Bright Data, ContactOut, Apollo,
  Vertex, Cloud Run. Name the provider the user connects (Google, Microsoft, Zoom, Recall) and nothing
  behind it.
- "This deployment", "configured", "enabled on the server". Say who can turn it on.
- Internal words: triage, enrichment, seat, grant.

`apps/web/src/lib/copyGuard.test.ts` fails when "Nylas", "this deployment" or "triage" reaches on-screen
copy; `lib/errorCodes.coverage.test.ts` holds the error messages to the same list. A mockup-backed
exception is listed in the guard by its full sentence.

## Known, left as the mockups draw them

- "mandate" in Team & access ("A mandate always keeps at least one lead"), the Strategy screens and some
  success toasts — `Position.dc.html`, `Strategy.dc.html`.
- "triage" in the Positions empty state — `Workspace.dc.html`.
- "Project type" in the New position modal, "scoped universe", "cos · cand".
