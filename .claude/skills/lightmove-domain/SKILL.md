---
name: lightmove-domain
description: LightMove's security and domain invariants, with full rationale. Load before ANY work touching auth, signup, login, OAuth/SSO, JWT, refresh tokens, sessions, workspace, membership, invitations, roster, onboarding, verification, password reset, RBAC, roles, permissions, clients, client representatives, or tenant isolation.
---

# LightMove domain rules — the full rationale

CLAUDE.md carries these as one-line invariants; this file is why each one holds. These paragraphs
are load-bearing — they document decisions that were expensive to learn. Don't act against them,
and don't strip them when editing.

## Identity is a work email; the organization is a workspace

**Signup asks for a work email**, because LightMove is sold to firms and the email domain is what tells
us which firm someone works at — it becomes the workspace's `email_domain` and it is what an invited
colleague's address is expected to look like.

That is a *signal*, not an enforced gate. Signup **can** reject consumer domains (gmail, outlook, …) via
`lightmove.email.validation.block-public-domains`, with `.public-domains` / `.extra-public-domains` as
the list — but it **defaults to `false`**, so a stock build accepts them. The test profile turns it on.
The address is still checked for shape, for disposable domains, and (via `mx-check-enabled`, on by
default) for a domain that exists and accepts mail: a non-existent domain and RFC 7505's "no mail here"
are both refused, while a resolver that times out fails open — our outage must not block a signup.

**A domain does not own a workspace.** One firm may run several — so `email_domain` is *not* unique.

**Membership is invitation-only.** Signup always creates a workspace (the creator is its `ADMIN`), and a
staff member founds a further one from Settings → Workspaces (`POST /workspaces`, the same creation gated
`staff` of the current workspace so a client representative cannot found a firm from a portal seat). Signup's
own door, `POST /onboarding/workspace`, is gated on verification alone, so it founds a *first* workspace
only and refuses anyone already in one (`ALREADY_IN_WORKSPACE`) — left open, it was a way around that
staff gate. The account row is locked before that membership is read
(`UserRepository.lockToFoundFirstWorkspace`): read first, a double-clicked step whose first submit committed
between the check and the account's load passed both the check and `@Version`, and founded two. Both doors share one creation budget per account (`workspace-creations-per-hour`); the
only way into an existing one is an admin's invitation, and accepting lands `ACTIVE` immediately — an
admin naming someone *is* the decision. **One second door, deliberately:** any staff member may name a
client representative (`CLIENT_RECORD_MANAGE` is granted to `MEMBER` as well as `ADMIN`), and that
person becomes a `CLIENT`-role member without an admin involved. A consultant who owns a mandate owns
its client contacts, and the reach they are admitting to is narrow — see the two tiers below. There is
no join request and no approval queue; a colleague whose firm is already here asks their admin for an
invite. A new invitee sets a password on the accept screen and is in at once:
`POST /onboarding/accept-invitation-signup` (public — token + name + password) creates their account
*already verified* and issues a session carrying the workspace, with **no separate email-verification
step**. The invite token, mailed only to the invited address, is the mailbox proof verification would
otherwise collect; the account's email is taken from the invitation, **never the request body**, so the
token can only ever mint the identity it was addressed to (that binding, plus the `existsByEmail` guard
that sends an already-registered address to log in, is the security of this path). An invitee who
*already* has an account is routed server-side instead: `/me` carries `pendingInvitations` (every
redeemable one, to workspaces they are not yet in) and the signed-in
`POST /onboarding/invitations/{id}/accept` redeems one token-lessly — an id not addressed to the caller is
`INVITATION_INVALID`, indistinguishable from one that does not exist.

**A user may belong to several workspaces; a session is in exactly one.** V1 enforced one active
membership per user with a partial unique index on `user_id`; V81 dropped it, because a consultant works
for two boutiques and a client representative is staff somewhere else. What did not change is that every
workspace-scoped request takes its tenant from the token's `wsId` and nothing else, so which workspace a
session is in has to be decided somewhere. `WorkspaceSelection` is that somewhere, and the rule is: the
workspace the caller prefers if they are an active member there, else the one they last chose
(`app_lm_user.last_workspace_id`), else the one they joined first, else none. Sign-in, the OAuth callback,
a verification link and a password reset all prefer the last chosen; a refresh prefers the refresh
token's own (`app_lm_refresh_token.workspace_id`), so the family remembers where it is. `last_workspace_id`
is written on every explicit choice — sign-in, switch, create, accept — and **never by a refresh**, or two
browsers open in two workspaces would overwrite each other's choice every fifteen minutes.

**`wsId` moves two ways, and only two.** A caller asks with `POST /auth/switch-workspace`; or a *web*
refresh finds the membership its family was in has ended (the member was removed, or the workspace
deleted) and falls through `WorkspaceSelection` to another. That second move is nobody's request, so it is
never silent: it is audited as `WORKSPACE_SWITCHED` with reason `MEMBERSHIP_ENDED` and the workspace left
as the target, and the SPA's `apiClient` compares the refresh's `wsId` with the one it held and, on a
change, restarts the tab from `/` with a notice ("You no longer have access to A — you're now in B"),
because its cache and route params belong to the workspace left. `/me` never falls through: it answers
for the token's exact workspace, or none, so it can never name a workspace the token does not carry. An
**extension** refresh never falls through either — a capture filed after a removal must not land in
another firm — so its session drops to no workspace until it is re-paired.

The switch answers `NOT_A_MEMBER` (404, the
same a stranger gets) unless the caller holds an active membership in the target, and it checks that
**before** rotating: `TokenService.rotate` is `noRollbackFor ApiException`, so a refusal thrown after the
rotation would commit it while the browser kept the burned cookie — and its next refresh would read as
theft and revoke the family. For the same reason the controller never expires the cookie on a refused
switch, and a cookie that is not the bearer's is refused (`TokenService.ownerOf`) before anything rotates.
The bearer is also the cross-site defence: another origin can make the browser attach the cookie but
cannot supply a token held in this app's memory, which is why the resource-server chain exempts bearer
requests from the double-submit check the cookie-only `/refresh` needs. Every tab shares the cookie, so a
switch in one moves them all; the SPA broadcasts it so the others reload at once rather than serving the
old workspace's cache under the new token until their next refresh. The extension's family is separate:
it is paired into the web session's workspace and stays there when the web app switches — re-pairing
moves it.

`(workspace_id, user_id)` stays unique whatever the row's status, so a member who left and is invited
back **rejoins** that row (`WorkspaceMember.rejoin`, roles replaced) — the insert the old code attempted
tripped the constraint. An invitation to a workspace the user is already active in is moot, accepted and
hidden from `/me`, never an error.

**A workspace's mode is presentation, never permission.** `AGENCY` (clients are separate hiring
companies) and `COMPANY` (clients are the firm's own business units) share one data model, one set of
routes and one RBAC catalog: nothing may branch an authorisation decision on the mode, and no row is
rewritten when it changes. That is what makes the admin's switch (`PUT /workspace/mode`,
`WORKSPACE_MANAGE`) safe to offer at all. It has no default at creation because the two modes draw
different screens, and a firm left in the wrong one by not noticing the question is worse than one
more required field.

**Verification is not cosmetic.** An unverified address is an unproven claim, so `require-verified-email`
is on and an unverified user reaches no workspace data. It gates the *creator* path — someone who typed
their own address into signup. An invited user skips it: the invitation link already proved the mailbox,
because the emailed token is the same proof a verification email exists to collect.

The verification link is not the *only* thing that proves it. A **password reset also verifies** the
address and materialises a held workspace — `PasswordResetService` publishes `EmailVerifiedEvent` on
purpose, because a reset link proves the same mailbox the verification link would. An unverified creator
who resets a password comes out verified, with their workspace built. What is gated is the *proof*, not
which email carried it.


## Tenant isolation

Every workspace-scoped query filters by the `workspace_id` **from the authenticated principal**, never
from a request parameter. `AuthPrincipal.requireWorkspaceId()` is the only supported way to get it.

The database enforces it too, as a backstop rather than a replacement (V184, V189, V190, `db-ops`): forced row-level
security on every tenant table reads `app.workspace_id`, which every connection is given at checkout from the same
principal. A path that is no signed-in request — a scheduled job, a public webhook, a worker woken by one — names
the workspace of the row it works on with `WorkspaceScope`; with none, tenant tables answer nothing. A door that
arrives with only a key — an invitation or API key's hash, an OAuth grant's, a Stripe customer, a booking slug —
resolves its workspace first (`TenantResolvers`, ids out and nothing else) and is then fenced like any request.
Membership and refresh tokens stay outside the fence on purpose: they decide which workspace a session is in, so they
are read before one is chosen. Never "fix" an empty read by widening the scope: find the row that names the
workspace, or resolve the key.

## Authorisation asks for an action, never a role

RBAC is data (`core/security/rbac`): `app_lm_role` / `app_lm_action` / `app_lm_role_action` are seeded
catalogs, memberships and project seats hold role **sets** via assignment tables, and permissions are
the union of the roles' actions. Adding a role or action = an INSERT migration + an enum constant;
`RbacCatalogTest` fails the build if the two drift. Controllers declare the gate with `@PreAuthorize`
over actions (`@workspaceAuthorizer.can(principal, 'MEMBER_INVITE')`,
`@projectAuthorizer.can(principal, #projectId, 'TEAM_MANAGE')`); the guard beans **re-read the
database** on every check and enforce by throwing `ApiException`, so denials keep their codes and
the 404 masking. The JWT's `roles` claim is coarse material only — up to 15 minutes stale, never trusted
for a role-sensitive decision.
Annotations live on **controllers only**: services reachable outside a request's SecurityContext
(everything `InvitationAcceptService` does for the anonymous accept-invitation-signup endpoint) keep imperative checks.
Invariants that need loaded state stay imperative too — a workspace keeps ≥1 holder of the workspace
`ADMIN` role (`LAST_ADMIN`) and every project ≥1 holder of `LEAD` (`PROJECT_LAST_LEAD`), and a project
seat holds no more than one staff role.

**Roles are re-read every request; account *status* is not.** It is checked at login and at refresh
(`TokenService.rotate`), so a user whose status turns `SUSPENDED` keeps a working access token for up to
15 minutes. Nothing sets that status today — there is no suspension surface, only the enum. Whoever
builds one must call `tokens.revokeAllSessions(userId, …)` there to close the refresh path, and accept
the ≤15-minute window on the access token or add a per-request status check to the guard beans.

**Client access is two tiers, and they are not the same decision.** The **registry** — client records
and who exists as a contact on them — is workspace `CLIENT_RECORD_MANAGE`, held by `ADMIN` *and*
`MEMBER`; minting a representative there names a person and shows them nothing. Giving that person a
**mandate** — mapping one the registry already holds, or creating and attaching in a single step, or
detaching — is project `CLIENT_ACCESS_MANAGE`, held by `LEAD` alone (plus the standing workspace-admin
bypass). Deliberately not part of `PROJECT_EDIT`: admitting an outsider to a search and moving its
target date are different decisions, and folding them together would hand the first away the moment the
second was widened to `RESEARCHER`.

A project's **content** reads (its strategy, position brief, and future tables) are seat-gated on the
project action `WORK_VIEW` (held by every seated role including CLIENT; workspace-admin bypasses),
**not** workspace `PROJECT_BROWSE` — a mandate's scope and brief are team-only. `WORK_EXECUTE` is the
write half, held by the staff roles and never CLIENT, so read and write access can be granted apart.
The project *list* rides any active membership (`@workspaceAuthorizer.member`), and **positions are seen
by the people on them**: the service answers every position to a holder of workspace `PROJECT_BROWSE_ALL`
(V232, ADMIN alone) and only the mandates the caller holds a seat on to anyone else, a pure client included
(`ProjectService.visibilityOf`). The same rule narrows the Clients page's mandate counts and drawer, and a
person's positions in the candidate pool are listed without the title of one the caller cannot work — the row's
chips and last activity, the drawer's Positions and notes, the person's history and the activity feed alike
(`PositionRedaction`), documents too; filtering the feed by such a position answers 404. One thing still shows through,
on purpose: the Clients page's Retained or Prospect reads every mandate a record has, so a member can tell a record has
work they are not on — that it exists, never what it is. Shared
reference data (`CompanyReferenceController`, currencies, templates) still rides `PROJECT_BROWSE`, which
MEMBER keeps: that is the market and the firm's vocabulary, not anyone's search.

**The workspace's people are staff-only, and a note is never content a client reads.** A person's notes
and history (V96) are what the firm thinks of an executive across every mandate — another client's
search included — so they ride `WORK_EXECUTE` under a position's own routes and workspace
`CANDIDATE_POOL_MANAGE` (V97: ADMIN and MEMBER, never CLIENT) under `/candidates`, and never
`CandidateResponse`, which `WORK_VIEW` serves to a client seat. A researcher seated on no mandate still
reads the pool (decision D2); a pure client reaches none of it by any route. Changing someone else's
note asks `WORKSPACE_MANAGE` — an action, never the ADMIN role by name. The same action carries the
team's own facts about a person (V98: owner, tags, do not contact) and every staff member may create a
tag; renaming, recolouring and retiring one is `WORKSPACE_MANAGE`'s. Reading the pool never confers work
on a mandate: filing someone onto a position, or writing a note about one, also asks that position's
`WORK_EXECUTE`.

**A platform role sits above every tenant and inside none.** The role-template library (V42) is the
first thing no workspace owns that someone still has to edit, so V57 added a third scope, `PLATFORM`,
with one role (`SUPER_ADMIN`). It now grants nine actions (`PlatformAction`): the template library, credit
grants, invoiced subscriptions, workspace restore and purge, and the platform console's prompts, put live, evals,
variables and sub-processor notices (`docs/platform-console.md`). Four things about it are deliberate:

- **It opens nothing inside a workspace.** `@platformAuthorizer` gates `/api/v1/platform/**` only and
  never calls `requireWorkspaceId()`; `ProjectAccess`'s workspace-admin bypass does not know it exists.
  A super admin is an ordinary member of their own workspace besides, and sees another firm's data
  exactly as any stranger does — a 404.
- **Granted outside the application only.** `ops/cloudsql/grant-platform-role.sh` writes
  `app_lm_user_platform_role`; there is no endpoint for it, because an app that could mint a super admin
  hands that to whoever compromises it. `harden.sql` leaves `lm_app` SELECT on the table — a real control
  once the table is not lm_app's own, a claim until then, like the rest of that file.
- **Never in the JWT.** `PlatformAccess` re-reads the grant on every check, so a revocation lands on the
  next request and a grant needs no new token; `/me` carries `platformActions` for the SPA to show the
  Platform tab, and nothing trusts it for a decision.
- **A miss is a 404**, not a 403 — the platform surface is not advertised to anyone who cannot use it. That holds
  for a bad request and a wrong method too: `PlatformRouteGate` answers the 404 to anyone holding no platform action
  from the security filter chain, because a route's own guard runs after its handler is found and its body bound,
  and a 405 or a 400 admits the route exists. `PlatformAuthorizationIntegrationTest` calls every platform route,
  with every method, as an admin, a member and a client.
- **Where the deployment says so, the role is not enough** (#1313, `lightmove.platform.require-two-factor`, off
  until every super admin there has enrolled). `PlatformTwoFactor` then asks two more things, after the action and
  never before it, so the 404 above still answers everyone else: an enabled factor on every platform route
  (`PLATFORM_TWO_FACTOR_REQUIRED`, 403), and on a high-impact one (`@RequireRecentTwoFactor`: a credit grant, an
  invoiced subscription, a prompt put live or rolled back, a variable changed or reset, a sub-processor change
  published) a code entered within `step-up-window` (`PLATFORM_STEP_UP_REQUIRED`, 403), given at
  `POST /api/v1/platform/step-up`. When the code was entered is a row (`app_lm_platform_step_up`, V234), never a
  claim: a token cannot say it, and a second instance must agree. It is the person's, not the session's — the
  access token names no session and the refresh cookie never reaches `/api/v1/platform` — and a code older than
  the factor it was entered for does not count, so turning two-factor off and on carries no window across. A new
  platform route takes `@RequirePlatformPermission` or `@RequireRecentTwoFactor`, one or the other: a route with
  neither skips the factor, and `PlatformTwoFactorIntegrationTest` names it.

A workspace's own template edits are a separate, ordinary workspace action (`POSITION_TEMPLATE_MANAGE`,
ADMIN), and they write the firm's own rows only: a firm's copy shadows the library template of the same
code for that firm alone, which is what lets the library and every firm's copy of it move independently.

**A workspace's provider apps are its admin's, and their secrets are never read back.** Settings →
Integrations (V106) chooses, per provider, Uncava's shared OAuth app or the firm's own — `WORKSPACE_MANAGE`
for the read as well as the writes, because the page lists the firm's app registrations and a client
seat or a researcher has no use for them. An own app's secret is write-only and encrypted (`core/crypto`), and
returning to the shared app deletes it rather than parking it. The calendar sync choice (`RECALL | DIRECT`) is
the same admin's, audited like the mode: on Recall the app's keys and each consultant's calendar refresh
token go to Recall.ai, a sub-processor, so the screen says so before anyone enters their own keys, and Direct
is always on offer for an IT department that will not let them leave.

**A direct mailbox's refresh token is stored, and is the one thing that can send as that person.** Nylas held
its own tokens; our own gateway (V107) cannot, so `app_lm_mailbox_connection.refresh_token_encrypted` holds
the provider's — sealed under the workspace and the consultant, never logged, never returned, decrypted only
into the token request or the Recall call that spends it. It is spent only through the OAuth app
`ProviderCredentialsResolver` answers for the connection's own workspace, so a token can never be refreshed
under another firm's app. A refusal is final: the mailbox goes to `ERROR`, its Recall calendar is released,
and only the consultant reconnecting brings it back — no retry spends a dead token twice. Recall's webhook can
take a mailbox out of service, so it is refused unless its Svix signature verifies and is under five minutes
old; a blank secret refuses everything rather than trusting an unsigned delivery.

## An API key reaches the public API and nothing else

**A key is a second kind of credential, so it gets its own door and no other.** The public API
(`/api/v1/public/**`) is its own security chain whose only authentication is an API key, read as an opaque
bearer token by `ApiKeyIntrospector`; every other chain authenticates by JWT and would refuse it. The reverse
holds too: a session's access token is not a key and opens no public route. That separation is the whole
point — an integration's key sits in a BI tool's config or a script's environment, far from the browser memory
the session token lives in, and a leaked key must not be a way into the app's own writes.

**Never more than its owner could do today.** A personal key's reach is
its scopes ∩ its owner's live permissions: the introspector refuses a key whose owner is no longer staff with
`API_KEY_MANAGE`, and `PublicApiAuthorizer` asks `ProjectAccess` for `WORK_VIEW` on every position read — both
re-read the database every call, as the guard beans do, so a removed seat or membership lands on the next
request. A workspace key (`SERVICE`, made only under `WORKSPACE_MANAGE`) reads its whole workspace and outlives
whoever made it, which is why only an admin may make or revoke one. Removing a member revokes their personal
keys in the same transaction, so a later rejoin does not revive them.

**Personal data needs its own scope, and a guess is not a fact.** Contacts and compensation are filled only for a
key holding `candidates.contacts:read` or `candidates.compensation:read`; without them they are null, never
omitted, so a client cannot mistake one for the other. A seniority, nationality, gender or years of experience a
model proposed and no researcher confirmed is sent as null: outside the product there is no badge to mark it.
Notes, the AI assessment, the nationality reading, `added_by` and custom fields never leave. Every read is an
audit line (`PUBLIC_API_READ`) naming the key — data leaving through a key is an export.

**Every public read and write is a capability** (reads since increment 9: `ReadCapabilities`, the same gate, the
surface's own audit line for a read's success). **A write needs three parties to agree** (V250, `docs/architecture/api-mcp-write-access-plan.md`).
Every write the public API or MCP offers is a `@Capability` method (`publicapi/capability`) calling the service the
screens call, and `CapabilityGate` (`core/capability`) stands in front of each one: the deployment's switch for that
door (`PUBLIC_API_WRITES_ENABLED`, `MCP_WRITES_ENABLED`; off, a 404 and no tool listed), the key's write scope, the
workspace admin's switch for that door (`app_lm_workspace.public_api_writes_allowed` / `mcp_writes_allowed`, both off
by default, and apart, since an AI app is a different risk from a script), then the owner's live `ProjectAction` — the
action the SPA's route asks, re-read every call. The order is deliberate: a caller the switch or scope refuses learns
nothing about the position, and a removal's `If-Match` is read only past the gate. A write brings its read, so a key
never changes what it cannot read back. A **workspace key writes as its own service account** (V251): an `app_lm_user` row of
kind `SERVICE`, named after the key, with no password, an address under `.invalid` and no membership — so every
`created_by` and activity line has someone to name, and nothing signs in as it or reaches a roster, a seat count or a
picker (a password reset skips it). It works every position of its workspace and runs none of them: the gate grants it
`WORK_VIEW`/`WORK_EXECUTE` alone. `Uncava-On-Behalf-Of` narrows it to an active staff member's own reach and puts the
change in their name; it never widens, and a personal key may not send it. An **OAuth grant holds no write** still (the consent screen offers reads only, so the step-up filter never sends a client to ask for a
scope no consent grants — the tool guard answers in a result instead). The **assistant is a third door** onto the same capabilities (`CallerVia.ASSISTANT`, V252): its model only
*proposes* (`ChangeProposalTools` stores a `ProposedChange` on the turn, its target found in the authorised mandate),
and the turn's own person confirms, once, each change then running as them through the gate — so the model never
holds a change it can make by itself, and the workspace's switches for keys and AI apps do not apply. MCP offers **no removal**: a destructive tool
waits for a confirmation the user gives the server, never one the model can give itself. `CapabilityCatalog` refuses
the start on a capability the gate could not check, and `docs/public-api/capabilities.json` is its reviewed snapshot.

**A key is stored as its hash and shown once.** `uncava_pat_` / `uncava_svc_` plus random bytes and a check
suffix; only SHA-256 is persisted, and the SPA holds the secret in component state while its dialog is open —
never a query or mutation cache, never storage.

## An AI app connects through OAuth, for one user in one workspace

**The MCP authorization server is Spring's, extended only where the standards need it** (`core/security/oauth`).
Three gaps were closed by hand, each for a reason: Spring 7.1 issues a public client no refresh token unless it
proves possession with DPoP, which no MCP client does (`RotatingRefreshTokenGenerator`,
`PublicClientRefreshAuthentication`); it neither requires RFC 8707's `resource` nor sends RFC 9207's `iss`
(`McpAuthorizationRules`, `ResourceBoundTokenRequests`, `AuthorizationEndpointReplies`); and its JDBC services keep
every token raw under fixed `oauth2_*` names (`HashingAuthorizationService`, our tables, hashes only).

**A grant is per workspace, so consent is per grant.** The workspace is chosen on the consent screen and travels
as the stored request's `workspace_id`; the token carries it as `wsId` and the MCP server takes the tenant from
there and nowhere else. The framework's consent store adds back every scope an earlier consent of the same user to
the same client held — it would re-grant contacts the user had just unticked — so `PerGrantConsentService`
remembers nothing and every connection asks again. Eligibility is staff, read as `API_KEY_MANAGE` like a personal
key's, checked when the request is stored and again at consent: a membership can end in between.

**The session's token is read early on that chain, and as a bare user id.** The framework validates an authorize
request before the resource server's filter would run and keeps whatever principal it found, so the session bearer
is read by a filter placed ahead of it. The principal is then stored inside the grant through Spring's Jackson
allowlist, which is why it is a plain `UsernamePasswordAuthenticationToken` of the user id — and why anything put in
a token's claims must be an allowlisted type (`ArrayList`, never `List.of`): the claims are stored too, and a refusal
to read them back fails every refresh.

**A refresh token rotates, and a replayed one is theft.** As with the session's family, a rotated-away refresh
token presented again deletes the grant, so the thief's copy and the client's newer token stop together; the
deletion commits before the refusal is thrown. Two requests racing on one refresh token or one code are
caught too: every grant read carries the hashes it held, and `save()` refuses (`invalid_grant`) under the row lock
when the row has moved on or gone, so one token is never redeemed twice and a revoked grant is never written back.
Budgets on the token endpoint are per address, the client's included: a public client's id is shared and secretless,
and a budget on the id alone let any stranger refuse every user of that app. Removing a member or deleting a workspace deletes its grants in the
same transaction, beside the API keys. A changed or reset password ends every grant the account holds, in every workspace,
as it ends every session — unlike an API key, which a person makes deliberately and can see in a list, a grant
can be made in one click by whoever held the session, so a takeover's grant must not outlive the takeover.

**A client introduces itself, and is believed only as far as its host.** MCP clients connect with no signup, two
ways. A dynamic registration (RFC 7591, Spring's endpoint with its validator and converter replaced) is open to anyone
— that is its purpose — so it is public, secretless, budgeted per address, pruned once unconnected, and **never shown
as verified**, whatever name it gives. A client id metadata document is the client's own URL serving its own
description; a document under a URL prefix we list is shown as verified — a prefix, never a bare host, because other
paths on the same host may serve what its users upload. Fetching it means our
server requests a URL a stranger typed, from inside our network: the fetch resolves the host and refuses it if **any**
address is not public, then dials exactly the addresses it checked (a DNS answer that changes between check and
connect cannot slip a private one past), follows no redirect, reads 5 KB and stops at one 5-second deadline for the whole
exchange — a host trickling a byte at a time is cut off there, not at each read, and a body past the cap is aborted
rather than drained, so an endless one is refused as too large, never mistaken for an outage. A document whose `client_id` is not the
URL it came from is refused. Its copy is kept for its `Cache-Control` lifetime; while the host is down a copy under a
day old keeps serving, so an outage there breaks no one's refresh, but a document that now fails our rules is refused at
once. One caller fetches a document at a time and a failure is not retried for five minutes, so a host that is down
costs one request its deadline, not every request. Revocation is answered from clients on file only, never a fetch, so
the one endpoint needing no proof cannot be made to request URLs. Redirects match exactly, but a listener on this machine may change port (RFC 8252): `localhost` is allowed beside
the IP literals because the command-line clients register it, and a private-use scheme (`cursor://`) is not, because any
installed app can claim one. A client revokes a token of its own grant with its id alone (RFC 7009 §2.1), and the whole
grant ends; the framework's own revocation reads tokens back by value, which a hashed store never holds.

**The MCP server takes two credentials and no third.** An AI client's access token, or an API key its owner opted in
with `mcp:use` — a scope that reads nothing, so a key made for a BI tool never quietly becomes an AI connection, and
existing keys do not have it. They are told apart by shape (a key's prefix and checksum), and a session token is
neither, so it is refused as a stranger's would be. An access token alone is not enough: its grant is re-read every call
(revoked from Settings, ended with a membership, a password change) and so is its user's staff access, as a personal
key's owner is, so a disconnected app stops at once rather than when its hour runs out. The caller rides the MCP
transport context to the tool, never a thread-local, because a tool may run off the request's thread; and the tool calls
our services in-process — no caller's token is ever forwarded anywhere. A browser page on another site is refused by
`Origin`, twice: by the endpoint's own CORS policy (bearer only, no credentials) and by the transport. Calls are
budgeted per grant or key, never per address: claude.ai and ChatGPT call from their own shared egress, so an address
budget on calls lets one tenant's agent loop refuse every other tenant of that client; an address spends a budget only
on refused credentials, which is where a guesser is. Only `@McpTool` beans are tools — the converter that would publish
every `ToolCallback` bean is excluded outright, so a tool written for the assistant can never reach a stranger.
A tool reads as the public API does — a `PublicReader`, `WORK_VIEW` per position for anyone but a workspace key — and a
scope it lacks is answered by what the credential can do about it: an OAuth token is stepped up (403
`insufficient_scope`, naming the scopes, so its client can ask for them), a key is told in a result, since only its
owner can change it. A tool's failure never reaches the model as an exception's message: `ApiException`'s message is the
internal detail, so every failure is a `McpToolRefusal` with a fixed sentence, and an unreadable position is one
sentence whether it is another workspace's or one the caller has no seat on, so a guess learns nothing.

**The two tokens never cross.** An MCP token is signed by its own key, has the MCP endpoint as `aud` and the
deployment origin as `iss`; the session decoder checks `iss=lightmove` and refuses any `aud`. Either check alone
would do; both are there so that a key ever shared by mistake still opens nothing.

**The MCP keypair is its own secret, and a deployment turns the server on deliberately.** `MCP_ENABLED` defaults to
off everywhere but `npm run dev`; turned on in `deploy.yml` it mounts `lightmove-mcp-jwt-*` beside the session's pair,
never instead of it. Replacing the MCP key refuses every access token at once and costs nothing else (refresh tokens
are hashes, not signatures); replacing the session key would sign everyone out. The guide users read is
`docs/mcp.md`, drawn at `/docs/mcp`: a change to what a client must do to connect belongs in it, in the same PR.

## An identity provider is configuration, not code

Adding Google, LinkedIn, or anything else that speaks OIDC is a `spring.security.oauth2.client`
registration block and **nothing else** — no enum constant, no migration, no SPA change. The
registration id *is* the provider: it names the button, the authorisation path
(`/oauth2/authorization/{id}`), Spring's callback (`/login/oauth2/code/{id}`), and the value stored
on the identity row (uppercased). `UserIdentity.provider` is therefore a plain `String` and V24
dropped the CHECK that used to enumerate them; `LOCAL` is the one non-provider value, meaning our own
password hash. `/auth/providers` returns the configured ids and the SPA renders a button per id, with
a generic mark for one it has no icon for. **Never branch on the provider in
`OAuth2LoginSuccessHandler`** — it reads standard OIDC claims only (`sub`, `email`, `email_verified`,
`name`, `picture`), which is the whole reason a provider nobody wrote code for can sign someone in.

**Where a provider departs from the spec, that too is configuration** — `lightmove.auth.oauth`
holds `pkce-unsupported-registrations` and `nonce-unsupported-registrations`, applied by
`ProviderQuirkAwareRequestResolver`, and LinkedIn is in both. Per-registration on purpose: Google
keeps PKCE and the nonce, and a test pins that so one provider's shortcomings can never quietly
weaken another's. Dropping the nonce costs the id_token→browser binding; what remains is the code
exchange itself (single-use, server-to-server over TLS with our secret) plus `state` for CSRF.

**The authorisation request rides a cookie, not a session.** The `state`, the PKCE `code_verifier` and
the `nonce` have to survive the trip to the provider, and Spring's default parks them in an in-memory
`HttpSession` on one instance — so a callback landing on another Cloud Run instance, or after a
restart, or past a session timeout, found nothing and told the user their sign-in had failed.
`CookieAuthorizationRequestStore` writes them to `lm_oauth_request` instead, single-use and cleared at
the callback, which is why the service needs no session affinity and nothing in `src/main` touches
`HttpSession` at all. Three things about it are load-bearing: **`SameSite=Lax`, never `Strict`** — the
callback is a top-level cross-site GET the provider initiates, and `Strict` withholds a cookie on
exactly that navigation, which is the bug it exists to remove; `Secure` and `domain` come from
`lightmove.auth.cookie.*` so there is one answer to "is this deployment on TLS" rather than two; and
the value is **deliberately unsigned** — nothing in it is a capability, the code is still redeemed
server-to-server with our secret, and the binding that matters is that the stored `state` equals the
one the callback carries. (Login CSRF is neither introduced nor fixed by this: planting a cookie is
the same primitive as planting a `JSESSIONID` was.)

Five things this cost an afternoon each to learn:

- A provider Boot ships no `CommonOAuth2Provider` preset for (LinkedIn) needs its endpoints — in the
  shared `provider:` block in `application.yml`, pinned rather than discovered from an `issuer-uri`,
  because discovery makes a provider outage into an application that will not boot — **and an
  explicit `redirect-uri`**, without which startup fails outright. LinkedIn additionally needs
  `client-authentication-method: client_secret_post`; its token endpoint rejects HTTP Basic.
- **`invalid_client` from LinkedIn is usually not about the client.** It is what it answers when
  Spring replays a `code_verifier` at a provider that never implemented PKCE. The credentials are
  fine; re-copying the secret finds nothing. To tell them apart, POST `grant_type=client_credentials`
  with the id and secret: a *valid* pair answers `access_denied` ("not allowed to create application
  tokens"), an invalid one answers `invalid_client`.
- **`invalid_nonce` arrives only after a successful token exchange** — it is id_token validation, not
  authentication. LinkedIn does not echo the nonce and does not list it in `claims_supported`.
- **`email_verified` is optional, and absence is not consent.** Spring coerces anything *present* to
  a Boolean, so the only ambiguous answer is the claim being missing entirely — which is what LinkedIn
  does, and why demanding `Boolean.TRUE` refused every LinkedIn login. Silence is trusted only for
  registrations listed in `email-verified-optional-registrations`, never by default: this handler
  links a provider identity into an *existing* account on a matching address, so "the provider did
  not say" must never read as "the provider said yes" for an IdP nobody vetted.
- **Linking into an account nobody verified wipes what its claimant set.** Anyone can sign up on someone
  else's address and never verify it. When the owner later signs in with a provider, linking that account
  as it stood left the claimant's password working — and the account verified — so they walked into
  whatever the owner built there (pre-account takeover). `UnverifiedAccountWipe` discards the password,
  every session, any second factor and every AI-app grant first; a verified account is linked untouched.
- **A provider's `picture` is a URL our server fetches**, and on many IdPs it is a user-editable field.
  It is asked for only when it is `https` and under 2 KB, and only through `HttpPictureFetcher`, which
  refuses a host resolving to any non-public address — otherwise a member could point it at our own
  network. Before V170 the link itself was stored and every colleague's browser fetched it.

**A failed OAuth login needs `OAuth2LoginFailureHandler`.** Spring's default redirects to
`/login?error` on the *API's* host, which in development is the API and answers 404 JSON — so the
real error never reaches anyone. Ours logs the provider's wording (configuration detail, useless to
the person signing in) and sends the browser to the SPA with `OAUTH_FAILED`. Both handlers route
refusals through `LoginErrorRedirector`, which lands on `web.oauth-success-path` (`/auth/callback`)
rather than `/login`: **one SPA route owns both outcomes**, because that route is what runs inside
the sign-in popup and a login screen rendered in a 500×640 window helps nobody. Outside a popup it
forwards to `/login?error=` and nothing looks different.

**Cancelling is not failing.** A provider answers a pressed Cancel with `error=access_denied`
(RFC 6749 §4.1.2.1; LinkedIn also spells it `user_cancelled_login` / `user_cancelled_authorize`),
which arrives at the failure handler indistinguishable from a bad client secret. It used to be
reported as one — "sign-in did not complete, try again" for someone who had simply changed their
mind. `OAUTH_CANCELLED` keeps them apart, and the SPA maps it to *no message at all*. The handler
branches on the **error code**, never on the provider: that distinction is what keeps it on the
right side of the yml-block rule.

**A first sign-in with a provider creates nothing until the terms are ticked** (#928). Every signup door asks for an
unticked box — the password form, the invited signup and this one — so an account's recorded acceptance is always
something its person did, never the moment a provider vouched for an address. For an identity and address nobody
holds, the success handler refuses what it always refused (reserved ids, no or unproven address, the work-email rule),
then parks the provider's claims in `app_lm_pending_registration` behind the `lm_pending_registration` cookie (the
challenge cookie's idiom: hashed, single use, minutes long, path-scoped) and answers `/auth/callback?challenge=terms`;
`POST /auth/oauth/registration` spends it and runs the same find-link-register path (`ProviderSignInService`) the
callback does, so an address that gained an account meanwhile is linked — wiped first if nobody verified it — rather
than doubled. That submit keeps the double-submit check: the cookie creates an account. Changed terms are asked again
over every signed-in screen (`termsUpdateRequired` on `/me`), and a tick names the version shown: one that is no longer
current is refused rather than recorded against terms the person never read.

**Sign-in runs in a popup** (`apps/web/src/features/auth/oauthPopup.ts`), so the app never unloads
and someone who backs out returns to the page they left. Three things about it are load-bearing:
`window.open` must be called *synchronously* in the click or the browser blocks it; a blocked popup
falls back to the full-page redirect, which is why that path must keep working; and **no credential
crosses between the windows** — the popup discards the access token in its URL unread and reports
only an outcome, while the opener mints its own token from the refresh cookie the server already
set. The popup reports over `postMessage` *and* a `BroadcastChannel`, because a
`Cross-Origin-Opener-Policy` anywhere in the round trip can sever `window.opener` silently; for the
same reason the SPA must never be served `Cross-Origin-Opener-Policy: same-origin`
(`SpaSecurityTest` pins that).

The profile picture is **ours** (V170): the person's own upload, or a copy of the provider's picture
downloaded after a *completed* sign-in commits (one stopped at the two-factor code changes nothing of the account)
— never the provider's link, which expired (LinkedIn's within weeks)
and was fetched from the provider by every colleague's browser. `app_lm_user.avatar_url` holds
`/api/v1/avatars/{token}`, public because an `<img>` carries no bearer; the token is the guard. The picture is
**owned by whoever supplied it** (`avatar_source`, V25): that source may refresh it on every sign-in, and anyone
else may only fill an empty one. Without the ownership rule the last provider used always won, so signing in with
an account that has no photo replaced a real picture with a generated monogram; providers send a monogram, not
nothing. A null source is a row older than the column and is claimed once. `USER` is the person's own choice — an
upload, or a removal — and no provider ever replaces it; a registration id `user` is refused for that reason, as
`local` is. The `picture` claim is fetched by our server, so it goes through `core/http`'s `GuardedHttpClient` —
the one guard every fetch of a stranger's URL shares (https, every resolved address public and dialled exactly, no
redirect, a size cap, one deadline). The photo is cached **privately**: a shared cache would keep serving a photo its
owner removed. The name follows the same shape and is only backfilled
when blank — it is editable here, and a provider must not overwrite what someone typed. `Avatar` still falls back
to initials when an image fails to load.

## Tokens are never stored raw

Refresh, verification and invitation tokens are 256-bit random values; only their SHA-256 hash is
persisted. Passwords are BCrypt(12).

**One deliberate exception: a profile photo's token** (`app_lm_user_avatar.token`) is kept as served. It is not a
credential — it opens one image and nothing else, as a booking link's slug opens one page — and the same raw link is
`app_lm_user.avatar_url`, drawn by every colleague's screen, so a hash beside it would protect nothing.

**The same exception for an email picture** (`app_lm_email_image.token`, a signature's photo or logo): it opens one
re-encoded picture, every email that carries it names it in plain sight, and the server must rebuild its link to draw a
signature, so it is kept as served. One token per picture, never per message or recipient, so it tracks nobody's
opening; and its fetches are never logged (`RequestLogFilter`, and the Cloud Logging exclusion in `ops/gcp/bootstrap.sh`).

The **refresh token** is httpOnly + Secure + SameSite, scoped to `/api/v1/auth`, and **rotates on every
use**. Presenting an already-rotated token is treated as theft and revokes the whole family. The access
token lives in **JS memory only** — never `localStorage`, because one compromised npm dependency would
otherwise walk away with a 30-day credential to a product holding executive-candidate PII.

## Two-factor authentication is the person's, and every sign-in door asks for it

**The factor belongs to the person, not to a membership** (`core/security/mfa`, V162). Sign-in happens before a
workspace is chosen, and one person may be in several (V81), so a factor per membership would be a second
authenticator entry per firm for the same login. What a workspace may decide is whether its members must have one
(#1082); the factor itself is `app_lm_user_mfa_factor`, keyed on the user. Its secret is sealed by `core/crypto` under
`EncryptionContext.ofUser` — the owner a user, the purpose prefixed `user:` so a user-bound ciphertext can never pass as
a workspace-bound one — and is answered once, at setup, never again. Recovery codes are 80 random bits each, so a bare
SHA-256 of one is as safe in the table as any token's, and one conditional `UPDATE … WHERE used_at IS NULL` spends one,
so two sign-ins racing on a code cannot both get it.

**Every door that turns a proved password, mailbox or provider identity into a session asks `SignInCompletion`**: login,
a password reset, a verification link and the OAuth callback. A reset is the one that matters — it proves the mailbox,
and a reset that signed straight in would let whoever reads the inbox skip the factor, which is exactly what the factor
exists to stop. Signup and invitation signup make brand-new accounts with no factor; a password change and extension
pairing start from a session that already passed. `OAuth2LoginSuccessHandler` answers a factor holder with the
challenge cookie and `/auth/callback?challenge=two-factor` — no `#token`, no refresh cookie, and no successful-login
stamp, since only the code clears the lock — and never asks which provider it was. `lightmove.auth.mfa.enabled` still
keeps the feature off in deployments until its rollout; a person who already has one is asked for the code whatever
the switch says.

**The challenge rides a cookie, never a body.** A right password from a factor holder earns `lm_mfa_challenge` —
httpOnly, SameSite as the refresh cookie, scoped to `/api/v1/auth/mfa`, five minutes, stored as its hash, single use —
and no refresh cookie. That is what lets #1082's OAuth popup finish the same way: the popup leaves the cookie, reports
only an outcome, and the opener sends the code; no credential crosses between the windows. The verify route is
CSRF-exempt like login, which is safe because the cookie it needs is SameSite.

**A right password does not clear the lockout counter for a factor holder; only the right code does**, and a wrong code
counts exactly as a wrong password (`LoginLockout`): same five strikes, same one email. Clearing it at the password
would hand anyone who has the password unlimited guesses at a six-digit code, five at a time. For the same reason a
reset that ends in a challenge leaves the count alone. Every refusal at the code step is one answer,
`MFA_CODE_INVALID` — wrong, replayed, expired, locked — with the real reason in the audit trail; it may name the code,
since only the password's holder reaches it. A code is refused a second time in its 30-second step
(`last_used_step`, under the factor's row lock).

**Turning it on asks for the current password as well as a code.** Without it a stolen session could enrol the
thief's phone and lock the owner out; it is the same reason a password change asks for the old one. Turning it on or
off ends every other session (`MFA_CHANGED`, not theft on replay) and tells the mailbox. **An account with no password
has none to give** — a Google or LinkedIn sign-in — so it proves itself the way a password would have: by a sign-in
moments ago (`lightmove.auth.mfa.recent-sign-in`, 10 minutes, read as the first token of the session's refresh
family) — a session stolen earlier cannot show one. Turning off and new recovery codes take the code
alone for such an account: a thief holding the session but not the phone has no code to give.

## The SPA and the API are one origin

That cookie is `SameSite=Strict` and **host-only** (no `domain`), and the SPA calls a relative `/api/v1`.
A browser therefore returns it only to the host that served the page. So the two are served together —
Vite proxies `/api` in dev; in production Spring serves the built bundle from `static/` and ships as one
Cloud Run container.

Don't split them across hosts. It looks free and isn't: **Firebase Hosting strips every cookie but
`__session`** on a rewrite (we need two), and any CDN that drops a `Set-Cookie` on the way back breaks
rotation — the next refresh looks like theft and revokes the family. Splitting means weakening the cookie
to `SameSite=None`, which is a real downgrade, not a config detail. The upgrade path is a load balancer
in front of two services, which keeps one origin.

`SpaResourceConfig` serves the bundle and the history fallback (`/auth/verify` is opened cold from an
email link, so it must not 404). `SecurityConfig`'s SPA chain matches by *exclusion* — anything outside
`/api/`, Actuator, and the OAuth2 redirects is public. **Every endpoint lives under `/api/v1`. Keep it
that way**; `SpaSecurityTest` holds the line.

## Auth errors are deliberately vague

"Invalid email or password" covers **every** password-login failure: wrong password, unknown account,
Google-only account, **locked account, suspended account**. The audit log records which; the client is
told only that the pair did not match. Anything else is a free account-enumeration oracle — a distinct
`423 ACCOUNT_LOCKED` was reachable only for an address that exists, so five wrong guesses confirmed an
account, more cheaply and more reliably than any timing attack. (`ACCOUNT_SUSPENDED` still exists and is
still thrown by the OAuth and password-reset paths; only password login stopped using it.)

Sameness is about the clock too. Every refusal that skips the password check pays for one BCrypt
comparison anyway — `PasswordPolicy.equaliseFailureCost`, against a decoy hash derived at startup.
Without it an unknown address answered in 26 ms and a real one in 276 ms, which told anyone who asked
whether an address is a customer.

Sameness holds under load too. Password login reads the account under a row lock
(`UserRepository.findByEmailForSignIn`): concurrent wrong guesses each bumped the failed-attempt count
under `@Version`, the losers answered 409 — which no unknown address can — and their count was lost.

A locked-out user therefore learns it **by email**, sent once when the lock arms (not on each later
attempt, or an attacker's dictionary run would flood the owner's inbox). The mailbox already proves
ownership, so it can carry what the login response must not. Note the lockout counter does not decay:
five failures lock for 15 minutes, and after the lock lapses the counter is still five, so the next
wrong password re-locks immediately. Only a successful login or a password reset clears it — deliberate,
since a decaying counter gives an attacker a free retry budget every window.

**SSO answers one sentence for every address until it ships.** `POST /auth/sso/discover` reads no account, domain or
workspace and is always `SSO_NOT_CONFIGURED`: an answer that varied by address would tell anyone which firms are
customers. The real per-workspace SSO (verified domains, OIDC/SAML) replaces the body of that endpoint and keeps the
screen; whatever it answers for a domain nobody verified must stay this same sentence.
