# Automation platforms: n8n, Zapier, Make and others

Research and plan, December 2026. Nothing here is built yet.

## 1. In short

- **Every connector is a thin wrapper over `/api/v1/public`.** Most of the work, and most of what decides how good the
  connectors are, is in our own API, not in the connectors.
- **The blocker is instant triggers.** Each platform's public listing expects the connector to register its own
  webhook through the API when a user switches a workflow on, and remove it when they switch it off:
  - Zapier does not allow static webhooks in a public integration.
  - n8n trigger nodes call `create` and `delete`.
  - Make instant triggers call `attach` and `detach`.
  - Power Automate needs a registration `POST` that answers a `Location` header, plus a `DELETE`.

  Today only an admin can add one of our webhook endpoints, only from a signed-in session, and only up to ten per
  workspace (`docs/webhooks.md`).
- **Order:**
  0. Document what works today.
  1. Make four additions to the API.
  2. Build the n8n node.
  3. Build the Activepieces piece.
  4. Build the Zapier integration.
  5. Build the Make app.
  6. Build Power Automate, Pipedream and Workato only when customers ask.

## 2. What we already have

| Surface | What a connector gets from it |
|---|---|
| Public API (`docs/public-api.md`) | 26 paths and an OpenAPI 3.1 document. Bearer API keys (`uncava_pat_`, `uncava_svc_`) and scopes. `GET /me` to test a credential. `Idempotency-Key` on adds, `If-Match` on removal, RFC 9457 errors with `code`, `/links` hand-offs |
| Webhooks (`docs/webhooks.md`) | Five events, Standard Webhooks signatures, retries, `actor.via` for echo suppression |
| MCP (`docs/mcp.md`) | Streamable HTTP with OAuth (reads) or a key (writes). It already serves any agent platform that speaks MCP, n8n's AI Agent included |

## 3. Gaps the platforms will hit

| # | Gap | Why it matters |
|---|---|---|
| G1 | No way for a key to subscribe a webhook | Every instant trigger on every platform needs it (see §1) |
| G2 | No change feed and no newest-first ordering | Zapier polls page one only, and needs results newest first, each with a unique `id`. Executives list "first mapped first". `Candidate` has `addedAt` but no `updatedAt` or status-change time, so "status changed" cannot be polled at all |
| G3 | No lookup routes for dropdowns | Several fields have no route that lists their values: `reasonId` (status reasons), `assigneeUserId` and `Uncava-On-Behalf-Of` (members), and `clientId` (clients). Users would have to paste UUIDs, and reviewers flag that |
| G4 | Writes are off in production | `PUBLIC_API_WRITES_ENABLED` defaults to `false` in `deploy.yml`, so every write route answers 404. Each workspace's external-writes switch is off too, so connectors must explain `EXTERNAL_WRITES_DISABLED` |
| G5 | No OAuth for `/public`, and keys last 365 days at most | Connections die once a year. MCP OAuth tokens carry the MCP audience and are refused on `/public`. A key is enough for v1: every platform accepts API-key auth |
| G6 | 60 requests a minute per key | n8n makes one call per item, so a 500-row sheet runs into 429s. Connectors must honour `Retry-After` |
| G7 | The production hostname is still `beta.uncava.com` | A connector stores the base URL. Fix the final hostname before anything is published |

## 4. Phase 1: the API (this repository)

### 4.1 Webhook subscriptions through a key (G1) — built

| Route | Does |
|---|---|
| `POST /api/v1/public/webhook-subscriptions` | `{ url, events[], positionId? }` → `201`, with a `Location` header and `{ id, url, events, positionId, secret, createdAt }` |
| `GET /api/v1/public/webhook-subscriptions/{id}` | `200`, or `404` once it is gone. n8n's `checkExists` calls this |
| `GET /api/v1/public/webhook-subscriptions` | Lists the calling key's own subscriptions |
| `DELETE /api/v1/public/webhook-subscriptions/{id}` | `204`. Callers treat `404` as done |

- **Scope and lifetime.** `webhooks:subscribe` (V288), which reads nothing by itself; each event type also needs its
  record's read scope (`WebhookEventType.readScope`). A subscription belongs to the key that made it: a revoked or
  expired key's subscriptions hear nothing more (checked when an event is queued and again before it is sent), and
  the hourly sweep deletes them. An owner who leaves has their personal keys revoked, so theirs go too.
- **Capabilities.** `webhooks.subscribe`, `webhooks.get_subscription`, `webhooks.list_subscriptions` and
  `webhooks.unsubscribe`, all `READ` behind `PROJECT_BROWSE`: a subscription changes nothing in the workspace and
  sends only what the key could poll from `GET /events`, so the admin's write switch does not gate it (§11.1).
- **What gets delivered.** Only what the key could read. A personal key hears the positions its owner works
  (`WORK_EXECUTE`), checked again when each event is queued. A workspace key hears every event. `positionId` narrows
  to one position the key works, else `404`.
- **Quota.** Up to 25 subscriptions per key (`409 WEBHOOK_SUBSCRIPTION_LIMIT_REACHED`), kept apart from the admin's
  ten endpoints.
- **Delivery rules.** The same address check (`GuardedHttpClient`), signing, retries and switch-off after 20 failures
  as an admin's endpoint. A target that answers `410 Gone` deletes its subscription.
- **Built on the webhook package.** `app_lm_webhook_endpoint` gained `kind` (`ADMIN` or `KEY`), `api_key_id` and
  `position_id`; `WebhookEventRecorder` and `WebhookDispatcher` serve both kinds, and the admin routes read `ADMIN`
  rows only.
- **Admin view — waits on a mockup.** Settings → Webhooks still lists only the admin's endpoints. Draw the list of
  key subscriptions (with a delete) in `uncava-design` first; until then revoking the key removes them.
- **The promise changed on purpose.** `docs/webhooks.md` now says an admin's endpoints are the session's alone, and a
  key may register only its own subscriptions.

### 4.2 Change feed for polling (G2) — built

- **Route:** `GET /api/v1/public/events?types=&positionId=&since=&order=&limit=`, newest first by default
  (`order=oldest` for a poller), `since` inclusive, `limit` 1 to 100 (25). Capability `events.list`.
- **Item shape:** each item is the exact webhook envelope (`id`, `type`, `occurredAt`, `workspaceId`, `actor`,
  `data`), under the delivery's own `id`.
  - Zapier can dedupe on `id`.
  - `performList` sample data then matches the live hook payload, which Zapier requires.
  - Make's polling epoch and n8n's `poll()` keep `occurredAt` as their cursor, overlapping a little and dropping
    ids already seen, since two changes committing together may be logged out of order.
- **Storage:** V287's `app_lm_integration_event`, written by `WebhookEventRecorder` for every event whether or not an
  endpoint listens, under forced RLS, purged after 30 days by the deliveries' hourly sweep. Any webhook consumer
  catches up on what it missed there.
- **Scopes:** the feed needs `projects:read`, and each type its record's read scope (`WebhookEventType.readScope`):
  `candidates:read` for `candidate.*`, `companies:read` for `company.stage_changed`.
- **Visibility:** the §4.1 rule — a person hears the positions they work (`WORK_EXECUTE`, `IntegrationEventReach`),
  a workspace key every position.

### 4.3 Lookup routes (G3) — built

Each route reads through its feature's existing service (`LookupCapabilities`, `PublicLookupService`). The
workspace-wide ones are gated on `PROJECT_BROWSE`, the screens' gate for shared reference data, so a workspace key
reads them as itself:

- `GET /statuses`, under `candidates:read`: each status with its reasons.
- `GET /projects/{projectId}/team`, under `projects:read` and `WORK_VIEW`: the staff seated on the position, as id,
  name and seat.
- `GET /members`, under `projects:read`: staff only, as id, name, work email and title, for `Uncava-On-Behalf-Of`.
- `GET /clients?q=`, under `projects:read`: live client records as id and name, for opening a position.

### 4.4 Switches and limits (G4, G6)

- Decide whether to turn on `PUBLIC_API_WRITES_ENABLED` in production. The per-workspace switch stays as it is.
- Keep 60 requests a minute. Document it in each connector, back off on `Retry-After`, and add bulk routes only if
  real use asks for them.
- Each connector sends its own `User-Agent`, such as `uncava-n8n/1.0.0`, so we can measure use.

### 4.5 OAuth for `/public` (G5), later

Use authorization code with refresh tokens, from the MCP authorization server, with a new audience for `/public`.
Register clients for Zapier and Make, whose callback addresses are fixed. Self-hosted n8n users bring their own client
or keep using a key. This is not needed for v1.

## 5. Phase 2: n8n node (first connector)

**Why first:**
- It is open source, and many firms that handle candidate data run it themselves.
- Its nodes double as AI Agent tools (`usableAsTool`).
- A package can ship to npm before n8n reviews it.

Reports on n8n 3.0 say unverified community packages no longer load by default (`N8N_UNVERIFIED_PACKAGES_ENABLED`),
and n8n Cloud shows verified ones only. So verification is the goal, not a nice-to-have.

- **Repository.** A new public GitHub repository, such as `uncava/n8n-nodes-uncava`, under the MIT licence, which n8n
  requires. It lives outside this monorepo, because npm provenance ties the package to the repository that publishes
  it.
- **Scaffold.** Run `npm create @n8n/node@latest` and pick the `declarative/custom` template. It needs
  `@n8n/node-cli` 0.23.0 or later (1.5.6 today). Its scripts are:
  - `npm run dev`: n8n in Docker, with hot reload;
  - `npm run lint`;
  - `npm run build`;
  - `npm run release`.

  Keep `n8n-node cloud-support` enabled: strict lint is what n8n Cloud verification needs.
- **Package rules for verification.**
  - The package name starts `n8n-nodes-` and carries the keyword `n8n-community-node-package`.
  - No runtime dependencies (`n8n-workflow` is a peer dependency).
  - No access to environment variables or the file system.
  - One service per package.
  - A README.
  - The npm repository URL and author match the GitHub repository.
  - It passes `npx @n8n/scan-community-package n8n-nodes-uncava`.
- **Credential, `UncavaApi`:** an API key field (password type), sent as `Authorization: Bearer`. It is tested with
  `GET /api/v1/public/me`.
- **Action node, `Uncava`.** Declarative style, with `usableAsTool: true`. Each resource has its own operations:
  - **Position:** Get, Get Many, Get Summary, Create, Set Target Date, Get Link.
  - **Executive:**
    - Get, and Get Many (filtered by status, stage, company or text);
    - Add, Change Status, Move Stage and Set Fields;
    - Remove, which reads the executive's `ETag` first, then sends `If-Match`.
  - **Company:** Get, Get Many, Search Market, Add, Move Stage, Set Fields.
  - **Task:** Get Many, Create, Change Status.
  - **Note:** Get Many and Add, on a company or an executive.
  - **Document:** Get Many, and Download as binary.
  - **Tag:** Get Many, Tag Person, Untag Person.

  How the node behaves:
  - **Choosing a position.** A `resourceLocator`: from a list (searching `GET /projects?title=`), by ID, or by the
    URL of its page in Uncava.
  - **Paging.** "Return All" pages through `page`, `size` and `totalCount`.
  - **Safe retries.** Every add sends an `Idempotency-Key` made from the execution ID and the item index, so n8n's
    *Retry On Fail* never adds anyone twice.
- **Trigger node, `UncavaTrigger`.** Programmatic style, because the declarative style has no triggers.
  - `webhookMethods.default`:
    - `checkExists`: `GET` the subscription.
    - `create`: `POST` with `getNodeWebhookUrl('default')`, keeping the id and secret in
      `getWorkflowStaticData('node')`.
    - `delete`: `DELETE` the subscription.
  - `webhook()`:
    - checks the Standard Webhooks signature with Node's built-in `crypto`, since no runtime dependencies are allowed;
    - returns the event;
    - offers "Fetch full record" (one `GET`) and "Ignore changes made by this credential".
  - Until §4.1 ships, a polling variant (`polling: true`, `poll()` on `/events`) can stand in.
- **Codex.** `Uncava.node.json` takes categories from n8n's community list, such as `Sales` and `Productivity`.
  Ship light and dark SVG icons.
- **CI and release.**
  - The template's `ci.yml` runs lint and build.
  - Its `publish.yml` publishes on a version tag with npm OIDC trusted publishing and provenance. Since 1 May 2026,
    n8n verifies only packages published this way.
- **Submission.** Submit on the n8n Creator Portal (`creators.n8n.io`), with a reviewer key on a demo workspace.

## 6. Phase 4: Zapier

- **Build with the Platform CLI.** Use `zapier-platform` 19.4, whose legacy `zapier` command is gone, rather than the
  web UI, so the integration has code review, tests and shared generated code. Keep it in a private repository. CI
  runs `zapier-platform test`; releases use `zapier-platform push`, then `promote` and `migrate`.
- **Auth.** An API key, tested with `/me`. The connection label is the workspace name.
- **Triggers.** All are REST hooks, with the `id` dedupe key coming from the event:
  - `performSubscribe` posts `bundle.targetUrl` to §4.1;
  - `performUnsubscribe` deletes it;
  - `perform` returns `[bundle.cleanedRequest]`;
  - `performList` reads `/events?limit=3`.

  The triggers are New Position, Executive Added, Executive Status Changed (optionally filtered by position and
  status) and Company Stage Changed. Hidden triggers fill the dropdowns: positions, statuses, team, tags and columns.
- **Actions:** Create Position, Add Executive, Change Executive Status, Move Executive Stage, Add Companies, Create
  Task, Add Note, Tag Person, Set Executive Fields.
- **Searches:** Find Position and Find Executive, each paired as "find or create".
- **Private first.** Customers join by invite link, and no review is needed.
- **Public.** Zapier's publishing requirements:
  - the product is publicly available;
  - the API is served over HTTPS;
  - English only;
  - every trigger and action is tested with live Zaps;
  - no static webhooks;
  - no trigger field labelled "… ID";
  - there is a help article;
  - reviewers get a test account.

  Zapier says it answers within a week, but some developers report about five weeks. After approval the integration
  carries a Beta badge, for 90 days according to third-party guides. Once public, its actions should also become
  reachable through Zapier's MCP and agents (not confirmed).
- **Review risk.** Membership in Uncava is by invitation only, and the host is called `beta`. Settle with Zapier
  early that Uncava counts as publicly launched.

## 7. Phase 5: Make

- **Build.** A custom app, written in Make's app editor or its VS Code extension and kept in git. It has these parts:
  - **Base:** the base URL, the bearer header, and errors mapped from `code`.
  - **Connection:** an API key, validated by `/me`.
  - **Modules:** actions, searches, polling triggers on `/events` (with `occurredAt` as the epoch), and instant
    triggers on an **attached dedicated webhook**. `attach` posts to §4.1 and keeps the id; `detach` deletes it.

  Community reports say Make does not run `detach` when a scenario is only switched off or deleted. The `410` rule
  and the per-key quota cover that.
- **Private sharing first.** Share the app by invite link.
- **Review.** Make's reviewers expect:
  - a test scenario for every module, one of them hitting an API error, with recent run history;
  - only the credentials the service needs;
  - secrets sanitised from logs.

  Every change to an approved app is reviewed again.

## 8. Other platforms, by demand

| Platform | How | Size | When |
|---|---|---|---|
| Activepieces | A TypeScript "piece", contributed as a pull request to the MIT repository and published to npm by their CI. Triggers use webhooks (`onEnable` / `onDisable`) or polling. Pieces also appear as MCP tools | Small, reusing the n8n mapping | Right after n8n (Phase 3) |
| Pipedream | Pipedream adds the app itself, on request. We then contribute Node.js components to `PipedreamHQ/pipedream` | Small | When asked |
| Power Automate / Logic Apps | A custom connector from **OpenAPI 2.0** (Microsoft does not support 3.x). A webhook trigger is `x-ms-trigger`, and its registration must answer `Location`, which §4.1 does. Certification goes through `microsoft/PowerPlatformConnectors` as a verified publisher | Medium | When an enterprise customer on Microsoft 365 asks |
| Workato | Ruby connector SDK | Medium | Enterprise demand only |
| Agent platforms (Claude, ChatGPT, n8n AI Agent, Zapier and Make agents) | The MCP server already serves them | None | Now, with documentation |

## 9. Shared engineering rules

- **One source of truth.**
  - Connectors are generated from `docs/public-api/openapi.json` and `docs/public-api/capabilities.json`.
  - Each connector's CI reads the live spec and fails on a breaking difference.
  - `PublicApiContractTest` already keeps the spec honest.
- **Words.** Labels follow `docs/glossary.md`: Position, Executive, Company. A connector cannot switch vocabulary per
  workspace, so keep the neutral words and say "position (mandate)" where agency workspaces would be confused.
- **Echo suppression.** Triggers offer "Ignore changes made by this connection". They match on `actor.via` and the
  key.
- **Personal data.**
  - Every demo or reviewer workspace holds synthetic people only.
  - Connector docs tell customers that a workflow moves candidate data to a processor they choose.
  - Contacts, compensation and demographics scopes stay unticked in the setup guide.
- **Versioning.**
  - n8n: bump the node `version` for a breaking change.
  - Zapier: `promote`, then `migrate`.
  - Make: every change needs approval, so batch them.

## 10. Plan of action

| # | Step | Where | Needs | Size |
|---|---|---|---|---|
| 0 | **Built.** Help pages: connect n8n (MCP Client Tool, or HTTP Request with a Header Auth credential), and Zapier or Make (catch hook plus an admin's Settings → Webhooks endpoint) | `docs/help` | none | S |
| 1 | Decisions in §11 | Product | none | none |
| 2 | **Built.** Lookup routes (§4.3) | `apps/api` | none | S |
| 3 | **Built.** Event log and `GET /events` (§4.2) | `apps/api`, migration | none | M |
| 4 | **Built**, but for the screen. Webhook subscriptions and `webhooks:subscribe` (§4.1); the screen once its mockup exists | `apps/api`, `uncava-design`, `apps/web` | 1, 3 | M |
| 5 | n8n node, actions first, then the trigger; verify on the Creator Portal | New repository | 2, then 4 | M |
| 6 | Activepieces piece | Upstream pull request | 5 | S |
| 7 | Zapier: private, then public | New repository | 2, 3, 4, demo workspace | M |
| 8 | Make: private, then public | New repository | 2, 3, 4 | M |
| 9 | OAuth for `/public` (§4.5) | `apps/api` | none | L |
| 10 | Power Automate, Pipedream, Workato | Varies | Demand | Varies |

## 11. Decisions needed

Steps 2 to 4 were built on the recommended answers to 1 and 4: any staff member's personal key may subscribe,
filtered by their own access, and v1 sends the existing five events. Either can still be changed.

1. **Who may subscribe?** Either any staff member with a personal key, filtered by their own access (recommended), or
   admins only.
2. **Writes in production.** Whether to turn on `PUBLIC_API_WRITES_ENABLED`.
3. **The final production hostname**, before anything is published.
4. **Events in v1.** Whether the existing five are enough. Candidates to add: `task.completed` and `document.added`.
   Notes stay out unless they get their own opt-in scope.
5. **Accounts.** Who owns the npm, Zapier, Make and n8n Creator Portal accounts, under a company identity rather than
   a person's.

## Sources

The platforms' documentation sites could not be fetched from the research environment. The claims below come from
search results quoting those pages, and from the `@n8n/node-cli` 1.5.6 package itself (its README and its templates'
`publish.yml` and `.agents/*.md`). Check each page again before submitting.

- n8n: [submit community nodes](https://docs.n8n.io/integrations/creating-nodes/deploy/submit-community-nodes/),
  [verification guidelines](https://docs.n8n.io/integrations/creating-nodes/build/reference/verification-guidelines/),
  [n8n-node CLI](https://docs.n8n.io/integrations/creating-nodes/build/n8n-node/),
  [@n8n/node-cli on npm](https://www.npmjs.com/package/@n8n/node-cli),
  [n8n 3.0](https://blog.n8n.io/introducing-n8n-v3/),
  [MCP Client Tool](https://docs.n8n.io/integrations/builtin/cluster-nodes/sub-nodes/n8n-nodes-langchain.toolmcp/)
- Zapier: [publishing requirements](https://docs.zapier.com/integrations/publish/integration-publishing-requirements),
  [private vs public](https://docs.zapier.com/integrations/quickstart/private-vs-public-integrations),
  [triggers](https://docs.zapier.com/integrations/build/trigger),
  [deduplication](https://docs.zapier.com/integrations/build/deduplication),
  [REST hook trigger](https://docs.zapier.com/platform/build/cli-hook-trigger),
  [zapier-platform-cli](https://www.npmjs.com/package/zapier-platform-cli)
- Make: [attached webhooks](https://developers.make.com/custom-apps-documentation/app-components/webhooks/dedicated/attached),
  [review prerequisites](https://developers.make.com/custom-apps-documentation/app-review/prerequisites),
  [detach not called](https://community.make.com/t/detach-directive-not-triggered-for-custom-app-webhook/99472)
- Others: [Pipedream contributing](https://pipedream.com/docs/components/contributing),
  [Activepieces contributing](https://www.activepieces.com/docs/build-pieces/sharing-pieces/contribute),
  [Power Platform connector FAQ](https://learn.microsoft.com/connectors/custom-connectors/faq),
  [webhook triggers](https://learn.microsoft.com/en-us/training/modules/create-triggers-custom-connectors/2-webhook-trigger),
  [certification](https://learn.microsoft.com/connectors/custom-connectors/certification-submission),
  [Standard Webhooks](https://www.standardwebhooks.com/)
