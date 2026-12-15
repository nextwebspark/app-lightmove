# Webhooks

Uncava tells an address you choose when something happens on a position: an executive's status changes, a company
moves stage, a position opens. Each message is a signed JSON `POST`, sent within about a minute of the change, whether
the change was made on screen, through an API key or by an AI app.

## Add an endpoint

Settings → Webhooks, as an admin. An admin's endpoints are managed only there, in a signed-in session: no API key or
AI app can add, change or read one. An automation tool registers its own address through its key instead
([below](#subscribe-through-an-api-key)).

1. Enter an `https://` address on the public internet.
2. Tick the events it should hear about.
3. Copy the signing secret, a `whsec_…` value. It is shown once; Uncava keeps it encrypted and never shows it again.
   Lost, rotate it.

A workspace holds up to ten endpoints (`409 WEBHOOK_ENDPOINT_LIMIT_REACHED`).

## Events

| Type | When | `data` |
|---|---|---|
| `candidate.status_changed` | An executive's status on a position changed | `positionId`, `candidateId`, `personId`, `fromStatus`, `toStatus`, `toStatusLabel`, `outOfProcess` |
| `candidate.added` | A position mapped an executive | `positionId`, `candidateId`, `personId` |
| `candidate.removed` | An executive was removed from a position | `positionId`, `candidateId`, `personId` |
| `company.stage_changed` | A company moved to another stage of a position | `positionId`, `companyId`, `fromStage`, `toStage` |
| `position.created` | A position was opened | `positionId`, `title` |
| `webhook.test` | An admin pressed Send test event | `endpointId` |

A message names records by id and statuses by key. **It never carries a note, a document, a task or a contact,**
nor a status's reason note. Read what you need through the [public API](public-api.md) with a key.

```json
{
  "id": "6f1c7b5e-…",
  "type": "candidate.status_changed",
  "occurredAt": "2026-11-28T16:20:51.101Z",
  "workspaceId": "0b9e…",
  "actor": { "kind": "USER", "id": "a41d…", "via": "API_KEY_PERSONAL" },
  "data": { "positionId": "…", "candidateId": "…", "personId": "…", "fromStatus": "identified",
            "toStatus": "contacted", "toStatusLabel": "Contacted", "outOfProcess": false }
}
```

- **`actor.kind`** is `USER`, `SERVICE` (a workspace key's own account) or `SYSTEM` (an automation).
- **`actor.via`** is the door: `UNCAVA` for the app itself, else `API_KEY_PERSONAL`, `API_KEY_SERVICE`,
  `MCP_OAUTH`, `MCP_API_KEY` or `ASSISTANT`. An integration that writes through a key can skip the echo of its own
  change by its key's actor and door.

## Verify a message

Headers follow [Standard Webhooks](https://www.standardwebhooks.com/), so any of its libraries verifies them:

| Header | Holds |
|---|---|
| `webhook-id` | The event's id: the same on every retry and redelivery, so dedupe on it |
| `webhook-timestamp` | Seconds since the epoch, when this attempt was signed |
| `webhook-signature` | `v1,<base64 HMAC-SHA256>` of `<webhook-id>.<webhook-timestamp>.<body>`, keyed with the secret's bytes after `whsec_` |

Refuse a message whose signature does not match, or whose timestamp is more than five minutes from your clock.

## Delivery

- **Answer 2xx within ten seconds.** Anything else, a timeout or a redirect is a failure. Uncava never follows a
  redirect, and sends only to addresses that resolve to the public internet, checked on every attempt.
- **Retries.** A failure is tried again after 1 minute, 5 minutes, 30 minutes, 2 hours, 6 hours and 24 hours, each
  attempt signed afresh, then given up.
- **Switched off.** An endpoint that fails 20 deliveries in a row is switched off, and Settings → Webhooks says so.
  Turning it back on resumes from the next event; Send again re-sends any failed one.
- **Order is not guaranteed.** Use `occurredAt`, and read the record through the API when the latest state matters.
- **Log.** Each endpoint's deliveries of the last 30 days are listed, with their attempts and answers; older ones
  are deleted.

## Subscribe through an API key

A tool such as n8n, Zapier or Make registers its own address when a workflow is switched on, and removes it when it
is switched off, through `/api/v1/public/webhook-subscriptions` ([public API](public-api.md)). The key needs
`webhooks:subscribe`, and each event type the scope its record is read under.

- **What it hears.** Only what its key could read: a personal key the positions its owner works, checked as each event
  is queued; a workspace key every position; `positionId` narrows it to one. A type the key cannot read is refused
  when subscribing, `403 API_KEY_SCOPE_MISSING`.
- **Sent the same way.** Signed with the secret answered once at subscribing, retried, and switched off after 20
  failures in a row, as an admin's endpoint is.
- **Gone with its key.** A revoked or expired key's subscriptions hear nothing more, deliveries already waiting
  included, and are removed within the hour. An address that answers `410 Gone` is removed at once.
- **Up to 25 per key** (`409 WEBHOOK_SUBSCRIPTION_LIMIT_REACHED`), apart from the workspace's ten.
- **Not in Settings → Webhooks yet.** That screen lists the admin's endpoints; a key's subscriptions join it once its
  mockup is drawn. Revoking the key removes them meanwhile.

## Catch up, or poll instead

Every event is also kept for 30 days whether or not an endpoint hears it, and a key reads it back with
`GET /api/v1/public/events` ([public API](public-api.md)). An endpoint that was down catches up there; a tool that
cannot take a webhook polls it instead. The feed answers the same envelope a delivery sends, under the same `id`.

- **Scopes.** The feed needs `projects:read`, and each type the scope its record is read under: `candidates:read`
  for `candidate.*`, `companies:read` for `company.stage_changed`. Asking for a type the key cannot read is
  `403 API_KEY_SCOPE_MISSING`; asking for none answers every type it can.
- **Whose.** A personal key hears the positions its owner works today (a seat held only as the client hears none);
  a workspace key hears every position. A position the key cannot work answers no events, never a refusal.
- **Parameters.** `types` (comma separated), `positionId`, `since` (an ISO instant, inclusive), `order`
  (`newest`, the default, or `oldest`) and `limit` (1 to 100, 25 by default).
- **Polling.** Ask `order=oldest` from a little before the last `occurredAt` you saw, and drop the ids you already
  have: two changes committing together may be logged out of order.

## For Uncava maintainers

- **Tables (V260).** `app_lm_webhook_endpoint` (the secret under `SecretCipher`, purpose `webhook-signing-secret`) and
  `app_lm_webhook_delivery`, both under forced row-level security.
- **Recording.** `WebhookEventRecorder` listens `BEFORE_COMMIT` to `CandidateStatusChanged`, `CandidateAdded`,
  `CandidateUnmapped`, `TriageCompanyMoved` and `ProjectCreated`. It writes one delivery per listening endpoint inside
  the change's transaction, so an event commits or rolls back with its change. `actor.via` comes from
  `CapabilityCallContext`, which `CapabilityGate` sets while a capability runs.
- **Sending.** `WebhookDispatcher` finds workspaces with deliveries due
  (`app_lm_workspaces_with_webhook_deliveries_due`). In each workspace's scope it claims rows with `SKIP LOCKED` under
  a ten-minute lease, longer than a whole batch can take, and commits before sending through `WebhookTransport` (`GuardedHttpClient.post`). It then
  records the outcome, fenced on the claim it answers, so a late answer never overwrites a newer one. The endpoint's
  failure count moves in one SQL statement. An hourly sweep calls `app_lm_purge_old_webhook_deliveries` and
  `app_lm_purge_old_integration_events`.
- **The event log (V287).** The recorder writes every event to `app_lm_integration_event` before it looks for an
  endpoint, in the same transaction, with the payload a delivery would carry; an import's quiet writes log nothing.
  `position_id` carries no foreign key, since the change behind an event may be the one removing its position.
  `PublicEventService` reads it for the feed: each type under `WebhookEventType.readScope`, and for a person the
  positions `IntegrationEventReach` answers (`WORK_EXECUTE`, re-read every call).
- **Key subscriptions (V288).** An `app_lm_webhook_endpoint` of `kind` `KEY`, with its `api_key_id` (cascading) and an
  optional `position_id` (no foreign key, as V287's). `WebhookSubscriptionService` makes, reads and removes a key's
  own; the recorder queues one only while `IntegrationEventReach` and the key's scopes allow it, the dispatcher
  checks the key again before sending and removes one answering 410, and the hourly sweep calls
  `app_lm_purge_lapsed_webhook_subscriptions`. The admin routes read `ADMIN` rows only.
- **Management.** `/api/v1/workspace/webhooks` is `WORKSPACE_MANAGE`: list, create (secret once), `PATCH` (events,
  `enabled`), delete, `POST …/secret` to rotate, `POST …/test`, `GET …/deliveries` and `POST …/deliveries/{id}/redeliver`.
  Audit lines (`WEBHOOK_ENDPOINT_*`, `WEBHOOK_SECRET_ROTATED`) name the endpoint's host, never its path, which often
  carries the receiver's own token.
- **The screen** is `features/webhooks` (Settings → Webhooks), drawn in `SettingsWebhooks.dc.html` (uncava-design #27).
