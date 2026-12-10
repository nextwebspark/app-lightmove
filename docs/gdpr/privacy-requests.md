# Privacy requests

A person's request about their data must be answered within one month of arriving (Art. 12(3)). Settings → Data &
retention → **Privacy requests** is the firm's list of the open ones, soonest due first.

## How a request gets on the list

| Door | Kinds | Row |
|---|---|---|
| The person's `/privacy/:token` page: Ask for a copy, Ask to delete | copy, deletion | `source = PRIVACY_PAGE`, received today (`PrivacyPageService` → `PrivacyRequestService.receivedFromPage`) |
| An admin's **Log a request** (email, phone, letter) | copy, deletion, correction, other | `source = LOGGED`, received on the day they give (not after today), with their optional reference |

An objection or an email's stop link is not a request to answer: it takes effect at once (do not contact and the
suppression list) and is never listed. A second open request of the same kind for the same person is one row: the page
adds nothing, and the dialog refuses it ("They already have an open request for this").

The due date is `received_on + 1 month`. Extending it by two months (Art. 12(3)) is not built: answer, or record the
extension in the reference and mark it answered once done.

## How a request leaves the list

| What the admin does | Answers |
|---|---|
| **Export data** on the person (`PersonSubjectAccessController`) | their open copy request (`EXPORTED`) |
| **Delete** the person, by hand or by a retention rule (`PrivacyRequestErasure`, a `PersonErasureContributor`) | every open request of theirs (`ERASED`); the row keeps no person |
| **Mark answered** in the drawer | that one (`MARKED`), audited `PERSON_PRIVACY_REQUEST_ANSWERED` |

A correction or "something else" is always answered by Mark answered, after the admin made the change.

## The reminder

`PrivacyRequestDueScanner` (the tasks' due-scan cron) claims each open request due within 7 days once
(`reminded_at`), walking only the workspaces V283's `app_lm_workspaces_with_privacy_requests_due` names, and
`NotificationRules` sends every admin (`WORKSPACE_MANAGE`) a bell row and an email: "{person}'s privacy request is due
in a week", linking `/settings/data?list=requests`. Its preference is the privacy request one.

## The reference

Kept in the audit log, which outlives an erasure, so it must never be the person's name:
`PersonDataRequests.of` allows 40 characters of `[A-Za-z0-9._/#-]` and refuses one containing their name.

## Table

`app_lm_privacy_request` (V283), forced row-level security. Backfilled with the page's copy and deletion requests of
the last 92 days from `app_lm_person_activity`, all open: an admin marks answered those already dealt with.
