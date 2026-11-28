# LightMove

Multi-tenant SaaS for executive search and talent mapping.

A **Workspace** is the tenant; its members run **Projects** (positions) — search mandates for client
companies. Product and feature detail: `CLAUDE.md` and `docs/architecture/`.

UI mockups live in the private repo `nextwebspark/uncava-design`; clone it beside this one:
`gh repo clone nextwebspark/uncava-design ../uncava-design`.

## Working with Claude Code

- `CLAUDE.md` loads into every session — keep it short; feature narrative goes in `docs/`.
- `.claude/settings.json` sets the shared **Concise** output style (`.claude/output-styles/concise.md`);
  override per person in `.claude/settings.local.json` or with `/output-style`.
- Task-specific detail is in `.claude/skills/` (see the skills table in `CLAUDE.md`).

## Run it locally

You need Java 21, Node ≥ 20 and Docker. No gcloud, no GCP role, no `application-local.yml`.

```bash
npm install
npm run dev
```

`npm run dev` starts a `postgres:16-alpine` container and the PDF converter (below), applies every
migration into the database, and boots the API and the SPA against them. The database is **yours** —
nothing you do locally reaches anyone else.

The one thing it cannot conjure is the company universe the Strategy screens search over. That is a
separate one-time step — see **The company universe** below.

### Windows

Every `npm run dev*` script (`dev`, `dev:api`, `dev:api:cloud`, ...) is Bash under the hood —
`ops/dev/api.sh`, `./mvnw` — because that is what Testcontainers, CI and every other contributor's
shell already are. npm on Windows defaults to `cmd.exe` for running package.json scripts, which
cannot execute them and fails immediately with `'.' is not recognized as an internal or external
command`. Point npm at Git Bash once, in your **personal, global** npm config — never the repo's own
`.npmrc`, since this is a per-machine fix, not something every contributor needs:

```bash
npm config set script-shell "C:\Program Files\Git\bin\bash.exe" --location=global
```

Everything else — Docker, Java, Node, `gcloud` — behaves the same as on macOS/Linux once that's set.

| | |
|---|---|
| Web | http://localhost:5173 |
| API | http://localhost:8080 |
| Actuator | http://localhost:9090 — separate port, loopback only |
| Database | `localhost:55433`, user `lm_app`, password `lm`, database `lightmove` |
| PDF converter | http://localhost:55434 — `ops/pdf-converter`'s image, loopback only (`/health`) |

```bash
npm run dev:db:psql      # a psql shell in the container
npm run dev:db:reset     # drop the data; the next boot re-runs every migration from V1
npm run dev:db:down      # stop the container, keep the data (and remove the PDF converter's)
```

The PDF converter is the image Cloud Run runs, built once from `ops/pdf-converter` on Gotenberg's multi-arch
`-libreoffice` variant (the first build pulls ~700 MB and the fonts) and rebuilt only when its Dockerfile or
font list changes. Nothing waits on it: if Docker cannot build or start it, the API boots anyway and
**Download as PDF** answers that it is unavailable. `PDF_CONVERTER=off npm run dev` skips it. Convert a file
by hand with `curl -F files=@CV.docx http://localhost:55434/forms/libreoffice/convert -o CV.pdf`.

Port **55433** avoids 5432 (usually taken by another project) and 55432 (the e2e stack's own throwaway
container, which `e2e/stack/down.sh` deletes). The two never collide, so an e2e run cannot wipe your
dev data.

### The company universe

`app_lm_apollo_companies` holds 71,822 GCC companies. An external pipeline owns it, nothing in this
repo can regenerate it, and it is far too large for git — so migrations create the table empty and
every Strategy screen renders blank until you fill it. Two ways to do that, and you only ever do it
once: the rows then survive `dev:db:reset`, which snapshots them out before the wipe and restores them
on the next boot.

**Someone hands you the file.** No GCP of any kind — the restore is a local `pg_restore`.

```bash
mkdir -p ops/dev/.cache
cp ~/Downloads/apollo.dump ops/dev/.cache/apollo.dump
shasum -a 256 ops/dev/.cache/apollo.dump   # compare with the sender before booting
npm run dev
```

The path and the filename are both exact — `ops/dev/db.sh` restores that one file, before the API
boots, so Flyway meets the table already there and `V23` no-ops. Look for `restored 71822 rows` in the
startup log. Put the file in place *before* `npm run dev`; if you have already booted, drop it in and
run `npm run dev` again — the restore loads into Flyway's empty table instead.

Transfer it as binary. A truncated or re-encoded archive fails part-way through the load and leaves
half a table, which is why the checksum step is not optional. The sender's copy is at the same path.

**Or pull it from Cloud SQL**, if you have the access described below plus `brew install
cloud-sql-proxy libpq`:

```bash
npm run dev         # once, so Flyway applies V23 and the table exists to copy into
npm run dev:db:apollo
```

This streams the table down over `cloud-sql-proxy` as your own read-only IAM identity and writes the
same `ops/dev/.cache/apollo.dump` on the way past. It refuses if the table already holds rows.

`ops/dev/.cache/` is gitignored and stays that way — it is licensed third-party data, not source.
Don't commit it, and don't forward it outside the team.

### Running against the shared Cloud SQL database

Only when you actually need the shared data — a new migration should be proven on the local container
first, because Flyway runs at boot and applies it to everyone the moment the API starts.

```bash
gcloud auth login
gcloud auth application-default login
gcloud config set project hak-talent-mapping

cp apps/api/src/main/resources/application-local.yml{.example,}   # fill in the lm_app password

npm run dev:cloud
```

This one needs `roles/cloudsql.client` on the `hak-talent-mapping` project — ask an admin. The database
already exists; you don't create it and you don't run a proxy. Note that `application-local.yml` may pin
`provider: resend` with a live key, which `npm run dev` overrides and `npm run dev:cloud` does not — see
**Precedence** below.

**OAuth sign-in** needs `application-local.yml` either way: it is where the Google and LinkedIn client
credentials live, and it is still read on the `local` profile that both commands use. Without the file
you get password auth only, and `GET /api/v1/auth/providers` reports the buttons as unavailable.

**`app_lm_companies` is empty locally.** The company universe is copied from the `brightdata` warehouse
by `ops/cloudsql/sync-companies.sh`, which only targets Cloud SQL.

Sign up with a **work email** — gmail and friends are refused, because the email domain is what tells us
which firm someone works at. **No email provider is needed:** `LogEmailSender` is the default and prints
the verification and invitation links straight to the API console.

**How it connects.** `application.yml` declares one datasource: a Cloud SQL **Java connector** URL —
no host, no IP allowlist, no proxy process. Your Google identity authorises the *connection*
(`roles/cloudsql.client`); the database login itself is `lm_app` and its password. `cloud-sql-proxy`
appears in exactly one place in this repo — `psql.sh` — and running the app never needs it.

`ops/dev/api.sh` steps around all of that by exporting `SPRING_DATASOURCE_URL` with a host in it: an
environment variable outranks every profile file, and a host-bearing JDBC URL never reaches the socket
factory. That is the whole trick, and it is the same one `e2e/stack/up.sh` uses.

**The `lm_app` password** is printed once, when the database is created, and cannot be recovered. Ask
whoever set the environment up, or reset it:

```bash
gcloud sql users set-password lm_app --instance=bright-gcc --prompt-for-password
```

**JWT keys are automatic.** On first boot the API generates an RSA keypair into `apps/api/.keys/`
(gitignored — never commit it). Only the `local`, `dev` and `test` profiles may do that: started with no
profile, as production is, the app refuses to boot rather than sign tokens with a throwaway key that
would change on every restart. Production points `JWT_PRIVATE_KEY_LOCATION` at real keys.

## Tests

```bash
npm test                      # both suites
cd apps/api && ./mvnw test    # 35 tests — needs Docker (Testcontainers runs a real Postgres 16)
cd apps/web && npx vitest     # 22 tests
```

Use **`./mvnw clean test`** if a result surprises you: an IDE Java language server writes its own output
into `target/classes`, and a stale broken class can survive an incremental build and surface as a runtime
`java.lang.Error: Unresolved compilation problem` inside a 500.

## Configuration

Secrets live in `apps/api/src/main/resources/application-local.yml`, which is gitignored. Everything below
can also be set as an environment variable.

| | |
|---|---|
| `LIGHTMOVE_EMAIL_PROVIDER` | `log` (default) or `resend` |
| `LIGHTMOVE_EMAIL_RESEND_API_KEY` | Resend key |
| `LIGHTMOVE_WEB_TRUSTED_PROXY_COUNT` | **0** by default: `X-Forwarded-For` is ignored and the socket peer is used. Set it to the number of reverse proxies actually in front of the app, or the rate limiter's per-IP budget becomes free to bypass |
| `JWT_PRIVATE_KEY_LOCATION` / `JWT_PUBLIC_KEY_LOCATION` | Required in production. See above |
| `MANAGEMENT_PORT` | Actuator's port. `9090` locally; **`8080`** on Cloud Run, which routes only one port into a container |
| `FLYWAY_ENABLED` | `true` locally and in tests. **`false`** in the deployed service — migrations are a deploy step, not a boot step |
| `DB_POOL_MAX` | Hikari pool size, **per instance**. `bright-gcc` is a `db-f1-micro` (~25 connections) and the `brightdata` ETL shares it |
| `STRIPE_SECRET_KEY` / `STRIPE_WEBHOOK_SECRET` | Billing's payments. Blank (the default) takes none: every workspace is invoiced. Locally, `stripe listen --forward-to localhost:8080/api/v1/billing/webhooks/stripe` prints the webhook secret to use |
| `BILLING_CONTACT_EMAIL` | Where billing emails and the app's Contact Uncava links send a workspace (default `billing@uncava.com`). In production, the repo variable of that name (`deploy.yml`) |
| `BILLING_ENFORCE` | `false` switches billing off for every workspace, existing ones included: no credit, trial, seat or fair-use refusal, no billing email but a failed payment, and no chip, prices, seat cost or Settings → Billing on screen (default `true`). Uses are still recorded, but finds still drain the month's credits and claim its low-credit warnings, so switch back to `true` at a billing month's start, or grant credits first. In production, the repo variable of that name (`deploy.yml`) |
| `STRIPE_PRICE_*` | The Stripe price ids of the Core and Pro seat (`_CORE_MONTHLY`, `_CORE_ANNUAL`, `_PRO_MONTHLY`, `_PRO_ANNUAL`) and of the two credit packs (`_PACK_100`, `_PACK_500`), from the same mode as the key. In production, `BILLING_ENABLED=true` plus repo variables of these names (`deploy.yml`) |

**Precedence.** An env var like `EMAIL_PROVIDER` only feeds a `${...}` placeholder in `application.yml`.
If `application-local.yml` sets the property *literally*, the placeholder is never consulted and the env
var silently does nothing. Use the full property path — `LIGHTMOVE_EMAIL_PROVIDER` — which outranks both
files.

This is not specific to email: **any** `${FOO:default}` in `application.yml` is dead on the `local`
profile if a profile file hardcodes that property, and nothing warns you. The rate-limit budgets are the
other one that bites — `application-local.yml` pins them to 100, so `AUTH_LOGIN_ATTEMPTS_PER_MINUTE` and
its siblings do nothing and the server looks unthrottled. Override with the property's own name
(`LIGHTMOVE_AUTH_RATE_LIMIT_LOGIN_ATTEMPTS_PER_MINUTE`) or the whole test run measures an unlimited API.

**Real email** needs Resend *and a verified domain*. Until a domain is verified, Resend delivers only to
the address your Resend account is registered under and 403s everything else — whatever `from` you set
(`onboarding@resend.dev` does not lift this). Verify at [resend.com/domains](https://resend.com/domains),
set `from-address` on that domain, then `provider: resend` plus the key. `privacy-from-address`
(`EMAIL_PRIVACY_FROM`) is optional; blank sends privacy mail from `from-address` too. A failed send does not roll back
the signup, but the verification token is stored **hashed**, so a link that fails to send is
unrecoverable — use `/auth/verify/resend`.

Every email is one layout — `EmailRenderer` — and each template states only what it says, so the HTML
and plain-text halves are rendered from the same sentence rather than written twice. The header's mark
is `apps/web/public/brand/uncava-mark-email-v1.png`, fetched over `lightmove.web.base-url`: mail clients
do not render SVG, so it is a Chromium screenshot of the same paths the app draws, produced the way the
OG card is ("Link previews" below) and for the same reason. Its filename carries a version because Gmail
proxies and caches every image it fetches, so a mark redrawn in place would leave the old one in
circulation. The wordmark beside it is text, which is what a reader who blocks images sees.

**Google sign-in** is not configured: `GET /api/v1/auth/providers` returns `{"google": false}` and the SPA
hides the button, because a button leading to a 404 is worse than no button. To enable it, create an OAuth
client with redirect URI `http://localhost:8080/login/oauth2/code/google` and put the id and secret in
`application-local.yml`.

**Actuator** listens on its own port, bound to loopback; on the app port everything past `health` and
`info` is denied. It used to sit on :8080 behind `hasRole("ADMIN")` — which is the *tenant* role every
workspace creator is granted, so any customer could read our metrics. A workspace role must never double
as a system-admin role.

> Cloud Run routes exactly one port into a container, so there Actuator has to share :8080
> (`MANAGEMENT_PORT=8080`) or there is no health endpoint at all. The port-based fence then stands
> itself down and the matcher-based one in `SecurityConfig` is what keeps `/actuator/prometheus`
> off the internet. `SpaSecurityTest` asserts that, and the test profile boots the deployed
> configuration so the assertion means something.
>
> The loopback bind (`management.server.address`) can only be set under the `local` profile. Spring
> Boot refuses to start when it is configured while Actuator shares the app port — and it checks
> whether the *property exists*, not what it holds, so no value can opt out of that.

## Troubleshooting

**Every request 400s, including a body-less `GET`, and nothing appears in the API log.**
Cookies on `localhost` are shared across every port and every project you have ever run there. Once the
`Cookie` header exceeds **8 KB**, Tomcat rejects the request at the connector — before Spring, before
routing, before anything that logs. Clear the `localhost` cookies (DevTools → Application → Cookies).

Rejections like that appear *only* in the Tomcat access log, which is off by default:

```bash
SERVER_TOMCAT_ACCESSLOG_ENABLED=true \
SERVER_TOMCAT_ACCESSLOG_DIRECTORY=/dev \
SERVER_TOMCAT_ACCESSLOG_PREFIX=stdout \
SERVER_TOMCAT_ACCESSLOG_SUFFIX= \
SERVER_TOMCAT_ACCESSLOG_ROTATE=false \
npm run dev
```

**A 403 from `/onboarding/*` or the workspace screen.** The account is not verified. Workspace data
requires a verified address — the email domain is our only evidence that someone works at a firm, and an
unverified address is an unproven claim. Click the link in the API console.

**"Your session was ended for security reasons" after opening a second tab.** Refresh-token theft
detection firing. Fixed — but if you see it, sign in again; the old family is revoked by design.

**Flyway: "Detected resolved migration not applied to database: N".** A migration in the tree is
numbered *below* one the database has already applied, and Flyway applies migrations in version order.
It will not quietly skip it — it fails, which is the point: at boot the API refuses to start, and in the
deploy pipeline the migrate step fails and the previous revision keeps serving. **Fix the number, never
the setting.** `outOfOrder=true` would make this particular case pass and every future one land in
whatever order the merges happened to fall — the check exists to stop a migration reading a schema its
neighbours have not built yet. Renumber the file above everything already applied. CI does this
comparison for you against `main` on every pull request and merge-queue entry.

**A migration renumbered after it was applied.** Renumbering is only safe while nothing has *applied*
the old number. A database that already ran it keeps a history row for a version that no longer exists
on disk, and the next boot fails the other way — "Detected applied migration not resolved locally: N".
Locally, `npm run dev:db:reset` is the whole answer. On the **shared** Cloud SQL dev database, drop the
stale row instead — the column it added is already there and the renumbered file is written to tolerate
that:

```bash
./ops/cloudsql/psql.sh -c "DELETE FROM flyway_schema_history WHERE version = '51';"
```

Never do this to production. Check first that the number really was never released: a release tag ships
the migrations in that tag, so `git ls-tree <tag> apps/api/src/main/resources/db/migration/` is the
honest record of what the deployed database has been asked to run.

## Reading the database (optional)

This is the **Cloud SQL** database. For the local Docker one, `npm run dev:db:psql` needs no setup at
all. Not needed to run the app either way — for querying the shared tables by hand:

```bash
./ops/cloudsql/psql.sh                                     # interactive shell
./ops/cloudsql/psql.sh -c "SELECT email, status FROM app_lm_user"
```

Needs `cloud-sql-proxy` and `psql` (`brew install cloud-sql-proxy libpq`; libpq is keg-only, so
`export PATH="/opt/homebrew/opt/libpq/bin:$PATH"`). The script runs a proxy with `--auto-iam-authn`,
connects as your Google identity, and tears it down on exit. **Read-only** — a human poking around
interactively should be able to look at anything and change nothing; writes go through the application,
where they are validated and audited.

> `gcloud sql connect` does **not** work for this. It prompts for a password, and an IAM principal hasn't
> got one — it authenticates with an OAuth token. That is the whole reason `psql.sh` exists.

This needs a *database* role, which is a separate thing from the `roles/cloudsql.client` you already have.
Migration `V2` grants `SELECT` to `$DB_IAM_USER`, but only on the run that first applies the schema, and
Flyway never re-runs a migration — so setting `DB_IAM_USER` on an existing database does nothing. To add
someone now, an admin registers them and grants by hand:

```bash
gcloud sql users create you@example.com --instance=bright-gcc --type=cloud_iam_user
# then, as an owner: GRANT USAGE ON SCHEMA public + GRANT SELECT ON ALL TABLES ... TO "you@example.com";
```

## Bootstrapping a new environment

Once per Cloud SQL instance — not something a developer joining the project runs.

```bash
DB_IAM_USER=you@example.com ./ops/cloudsql/create-database.sh   # database, app user, IAM principals
DB_IAM_USER=you@example.com npm run dev:api:cloud               # Flyway applies the schema; V2 grants you SELECT
```

`create-database.sh` is idempotent — on an existing database it says so and changes nothing.
`ops/cloudsql/harden.sql` locks down the company reference table, and `ops/cloudsql/sync-companies.sh`
fills it from the `brightdata` warehouse. It also creates the indexes a migration cannot on a table it does
not own (V74's audit index, V112's universe name index): **re-run it as `postgres` after any deploy whose
Flyway log warns that one was not created**, since nothing else fails or alerts when it is missing.

## Deploying

**One Cloud Run service, serving both halves.** The SPA is built into the jar and served by Spring from
`static/`; the API is the same process. **Merging to `main` ships nothing** — it runs CI and stops
there. Shipping is a separate, deliberate act: the **Release** workflow cuts a `vX.Y.Z` tag and deploys
that tag.

That is not a packaging shortcut — it is the auth model. The refresh cookie is `SameSite=Strict` and
**host-only**, and the SPA calls a relative `/api/v1`, so the browser only ever returns that cookie to the
host that served the page. **The SPA and the API must be one origin.** One container makes them one by
construction. (It is the same reason the Vite dev server proxies `/api` instead of pointing at :8080 —
dev already behaves like production.)

This rules out the obvious splits, which is worth knowing before someone re-proposes them:

- **Firebase Hosting rewriting to Cloud Run** — Hosting strips *every* incoming cookie except `__session`,
  so it can CDN-cache dynamic responses. Two cookies have to reach Spring (`lm_refresh` and `XSRF-TOKEN`)
  and only one can be called `__session`. There is no rename that saves it.
- **A CDN proxying `/api` from another origin** — the refresh token **rotates on every use**, so any hop
  that drops a `Set-Cookie` on the way back trips theft detection and revokes the whole family.

### Releasing

Actions → **Release** → *Run workflow*, and pick `patch`, `minor` or `major`. It refuses to run unless
CI is green on `main`, works the next version out from the latest tag, pushes it, publishes a release
whose notes are the merged PR titles since the last one, and hands that tag to **Deploy**. The first
release is `v0.1.0` — there is nothing yet to bump from.

To redeploy a tag, or roll back to an older one, run **Deploy** by itself and give it the tag. It
rebuilds from that commit, so it costs a few minutes. When a revision for the image is still around,
moving traffic is instant instead:

```bash
gcloud run services update-traffic lightmove --region us-central1 --to-revisions=lightmove-00042-abc=100
```

**Rolling the image back does not roll the schema back.** Flyway only goes forwards, so an older tag
is safe only where the older code tolerates the newer schema — true of an added column, false of a
renamed or dropped one. Crossing one of those needs a compensating migration, not an older tag.

### First time

```bash
./ops/gcp/bootstrap.sh              # service accounts, WIF, Artifact Registry, empty secrets — idempotent
./ops/cloudsql/create-migrate-role.sh
```

Then set the GitHub variables and the secret *values* that `bootstrap.sh` prints. The JWT keypair is
generated once, **on your machine, never in CI** — a pipeline that mints a signing key is a pipeline that
logs one. Losing it signs everyone out (access tokens live 15 minutes, refresh tokens are in the database,
so no data is lost); leaking it lets anyone mint a token for any user.

### Custom domain

The app is reached at `https://beta.uncava.com`; the service's own `run.app` URL redirects there
(`CanonicalOriginRedirectFilter`). DNS is on Cloudflare with the proxy **off** — the grey cloud — so
Google issues and renews the certificate; the orange cloud intercepts the validation request and the
mapping never leaves *pending*. A Cloud Run domain mapping is free and the preview status is fine
for a beta; the production domain goes behind a global external load balancer instead.

```bash
gcloud domains verify uncava.com          # once, in Search Console, as the account running gcloud
gcloud beta run domain-mappings create --service lightmove --domain beta.uncava.com --region us-central1
# Cloudflare: CNAME beta → ghs.googlehosted.com, DNS only. Then wait for the certificate:
gcloud beta run domain-mappings describe --domain beta.uncava.com --region us-central1
```

Then set the `PUBLIC_BASE_URL` repository variable to `https://beta.uncava.com` and deploy: the deploy
reads it instead of the service URL, so `WEB_BASE_URL`, the CORS allow-list, both OAuth redirect URIs
and the bundle's link-preview tags (below) carry the domain. The identity providers have to hear about
it too — Google's OAuth client needs
`https://beta.uncava.com/login/oauth2/code/google` as an authorised redirect URI and LinkedIn's app
the `linkedin` twin — and the next extension release is built with
`LM_WORKSPACE_ORIGIN=https://beta.uncava.com`, which changes its host permission and so goes through
Web Store review. Sessions do not survive the switch: the refresh cookie is host-only, so everyone
signs in again on the new host. Old email links still land — the redirect keeps the query string.

Transactional mail is sent as `noreply@uncava.com`, which means `uncava.com` verified in Resend: its
DKIM and SPF records and a `_dmarc` TXT live in Cloudflare next to the CNAME, and the `EMAIL_FROM`
variable names the address.

Privacy notices and consent emails (`EmailRenderer.renderPrivacyMail`) have a sending address of their own,
`EMAIL_PRIVACY_FROM` (#1493). It is deliberately left blank, so they leave from `noreply@uncava.com` like
everything else: one domain, no subdomain (decided 2026-11-26, `governance-decisions.md` B15). The firm stays in
the display name and its privacy contact stays the Reply-To. To split them onto their own domain later, add that
domain in Resend, add its DNS records in Cloudflare, and set the variable once Resend shows it verified. Resend
refuses a sender on a domain it has not verified.

### Warm hours

The service scales to zero, and the first load after ~15 minutes idle pays a JVM boot. Testing happens
in Dubai hours, so two Cloud Scheduler jobs hold one instance warm only then: minimum instances go to 1
at 06:45 and back to 0 at 22:00, `Asia/Dubai`, every day.

```bash
./ops/gcp/schedule-warm-hours.sh    # API, service account, both jobs — idempotent, re-run freely
gcloud scheduler jobs pause lightmove-warm-up --location us-central1    # stop paying for it
```

They set the **service-level** minimum, which changes in place with no new revision. The deploy passes
no `--min-instances` and must not: that flag is the *revision-level* minimum, the larger of the two
wins, and every change to it ships a revision — the cold start the schedule exists to remove. A release
during the window leaves the instance warm.

### Link previews

Pasting a link to the app into WhatsApp, Slack, LinkedIn, iMessage or X draws a card: the title, one
sentence, and `apps/web/public/og-image-v2.png` (1200×630, the mark and wordmark on the dark ground). The
Open Graph and Twitter tags that say so are in `apps/web/index.html` — **not** set by React, because
none of these crawlers runs the bundle; they read the shell Spring returns and stop. Their URLs must be
absolute, so `vite.config.ts` substitutes `__PUBLIC_BASE_URL__` at build time from the same
`PUBLIC_BASE_URL` the deploy uses, falling back to the mapped domain.

Every one of them caches a card by URL, for days, and LinkedIn and WhatsApp most stubbornly of all.
Redrawing the image in place therefore leaves the old picture in circulation, so **the filename carries a
version**: `og-image.png` shipped in v0.3.0 wearing the mark the app has since replaced, and the redrawing
went out as `og-image-v2.png` rather than over the top of it. A next one takes `-v3`. LinkedIn's
[Post Inspector][li] and Facebook's [Sharing Debugger][fb] re-fetch on demand, which is the only way to
see a change before the cache expires.

The card is a rendering, not a drawing by hand: an HTML page laid out in the app's own tokens, screenshot
at 1200×630 with headless Chromium. Redraw it that way — the composition is the auth screen's lockup
(`AppIcon` and the wordmark) over the dark ground, and matching it by hand in an image editor is how the
two drift apart.

[li]: https://www.linkedin.com/post-inspector/
[fb]: https://developers.facebook.com/tools/debug/

### What ships, and what does not

| | |
|---|---|
| `min-instances` | **Not set by the deploy.** It is the *service-level* minimum, owned by `ops/gcp/schedule-warm-hours.sh` ("Warm hours" above): 1 from 06:45 to 22:00 Asia/Dubai, 0 overnight, about $2–4 a month at the idle rate. A deploy leaves it alone. Outside the window the price is a cold start — measured at **~5s**, not the 15s a Spring Boot app usually costs |
| `max-instances 3` | **Not** the default of 100. 3 × `DB_POOL_MAX=5` = 15 connections, under the `db-g1-small`'s ~50 — which the `brightdata` ETL also draws on. Raise this and you can take down the neighbours |
| `concurrency 200` | Every open tab holds two live streams, which count against it but wait without a thread. Tomcat's 200 platform threads match it; raise both together |
| Version | One `--build-arg` (`APP_VERSION`, the release tag) feeds both halves of the image: vite freezes it into the bundle, where the left rail renders it, and Spring reports it at `/actuator/info`. Baked, never set on the service — an image must not be able to disagree with itself. Every local build reads `dev` |
| Image tag | The release version **and** the git SHA, never `latest`. The version is what you ask for; the SHA still answers which commit is serving if a tag is ever moved |
| Frontend bundle | The `vite build` output and nothing else: **no sourcemaps** and no build-machine paths. A scan of a *developer's* machine sees `/src/...` and an absolute local path because that is the Vite **dev server** serving unbundled modules — it only ever runs under `npm run dev` and is never in the image |
| Flyway | **Not in the container.** It runs in the deploy pipeline as `lm_migrate`, so a bad migration fails the deploy and the old revision keeps serving. `lm_app` holds no DDL, which is what finally lets `harden.sql` be applied |
| Email | `EMAIL_PROVIDER=log` until a domain is verified with Resend. The verification link goes to **Cloud Logging**, and you complete a signup by reading it out |

### The PDF converter

**Download as PDF** (`docs/candidate-documents.md`) and, later, the confidential report need LibreOffice, which
does not fit the API's 1 GiB Alpine image. It runs as a second Cloud Run service, `pdf-converter`, in the API's
own project and region: Gotenberg **9.10.3**'s `-libreoffice-cloudrun` image (`ops/pdf-converter/Dockerfile`,
pinned by digest and scanned by the Security workflow's `PDF converter image` job) with the fonts Word templates name — Carlito and Caladea (Calibri's and Cambria's metrics), Liberation and Noto
from the base image, and Open Sans, Poppins and Arbutus Slab from `google/fonts` at a pinned commit, each file
checked against `fonts.lock` and kept with its OFL licence.

| | |
|---|---|
| Who may call it | **IAM, not the network.** `--no-allow-unauthenticated`, and `roles/run.invoker` for `lightmove-api` alone; anyone else gets a 403. The API sends a Google ID token for the service's URL on every call (`GotenbergPdfConverter`, from the metadata server, reused until it nears expiry) |
| What it runs as | Its own `pdf-converter` service account, holding **no role**: a malicious document that took over LibreOffice would find an identity that can reach no bucket, secret or other service |
| What it can do | The LibreOffice and PDF routes only — no Chromium in the image, `--api-disable-download-from` and `--webhook-disable`, so no request can make it fetch a URL. `--api-timeout=45s`, `--api-body-limit=32MB` (Cloud Run's HTTP/1 ceiling) |
| What it can reach | **Nothing.** Every packet goes into `bootstrap.sh`'s `pdf-converter` network (Direct VPC egress, `--vpc-egress=all-traffic`), which has no Cloud NAT, no Private Google Access and a rule denying every egress. Inside, LibreOffice 26.8.3 (past CVE-2024-12425/12426's fix) runs on Gotenberg's profile, which blocks untrusted links and never updates them: `GotenbergPdfConverterContainerTest` shows a document's linked image, `INCLUDEPICTURE`/`INCLUDETEXT` field and ODT section link are not fetched, over HTTP or from its disk |
| Size | 1 vCPU, 2 GiB, `--cpu-boost`, concurrency 4 (LibreOffice converts one file at a time per instance), min 0, max 3, 60s timeout. A cold start costs a download a few seconds |
| What it keeps | Nothing. Each document is converted in the request and Gotenberg deletes its working files when it answers; the API caches no PDF either |
| Deploys | `deploy.yml` builds and deploys it before the migration when the `PDF_CONVERTER_ENABLED` variable is `true`, re-binds the invoker, checks an anonymous call is refused, and hands the API `PDF_CONVERTER_URL` and `PDF_CONVERTER_AUDIENCE`. By hand: `GCP_PROJECT=… GCP_REGION=… ./ops/gcp/pdf-converter.sh`, then `ops/gcp/deploy.sh`. `ops/gcp/bootstrap.sh` makes its account and lets the deployer run it |
| Off | No URL: the API logs that no converter is configured, no document offers **Download as PDF** (`pdfConvertible` is false) and every original still downloads. The e2e stack runs this way |

**Ingress stays public, behind IAM.** The API has no VPC, so the converter's ingress cannot be `internal`; it keeps
a `run.app` URL that refuses any caller without an invoker's ID token. Putting the API on a VPC too would let ingress
become `internal`: a follow-up. **Before turning on `PDF_CONVERTER_ENABLED`**, re-run `ops/gcp/bootstrap.sh` so the
`pdf-converter` network exists — without it the deploy step fails rather than deploying a converter with egress.

Gotenberg 9 rather than 8: 8.40.0 is the last 8.x, and 9 drops Java, Python and the PDF tools from the image (less to
patch) and runs LibreOffice as a supervised LibreOfficeKit process. Both sample report templates render as they did on
8.40, now in their own fonts.

### Verify a deploy by hand

The pipeline smoke-tests health, the SPA, and that Actuator and the API are still shut. The one thing it
cannot check for you:

**`TRUSTED_PROXY_COUNT` must be measured, not guessed.** Behind Cloud Run, Tomcat's `RemoteIpValve`
(`forward-headers-strategy: native`) may already resolve the real client, making **0** correct rather
than 1. Guess it too high and `X-Forwarded-For` becomes attacker-controlled: the rate limiter's per-IP
budget is free to bypass and the audit log records fiction. It defaults to `0`, which fails *closed*
(everyone shares one bucket) rather than open. Log the header against a request from a known IP, then
set the variable and assert it with a test.

## Layout

| | |
|---|---|
| `apps/api` | Spring Boot 4.1 (Java 21, Maven) |
| `apps/web` | React 19 SPA (Vite 8, TypeScript, Tailwind v4) |
| `Dockerfile` | Multi-stage: builds the SPA, copies it into the jar's `static/`, one image |
| `../uncava-design/` | HTML mockups (separate repo) — **the source of truth for all UI** |
| `ops/dev/` | `db.sh` (the local Docker Postgres), `pdf-converter.sh` (the local PDF converter) and `api.sh` (the API pointed at both) — what `npm run dev` runs |
| `ops/cloudsql/` | Database bootstrap, hardening, the `lm_migrate` role, and `psql.sh` |
| `ops/gcp/` | `bootstrap.sh` — everything on GCP the first deploy needs, idempotent; `schedule-warm-hours.sh` — the Dubai-hours minimum-instance schedule; `pdf-converter.sh` — the PDF converter's build and deploy by hand |
| `ops/pdf-converter/` | The PDF converter's image: Gotenberg's LibreOffice variant and the pinned fonts (`fonts.lock`) |
| `.github/workflows/` | `ci.yml` gates; `release.yml` tags and releases; `deploy.yml` builds, migrates, deploys, smoke-tests |
| `docs/` | Feature docs; start at `docs/architecture/` |

[CLAUDE.md](CLAUDE.md) has the rules that shape the code, and the traps this codebase has already fallen
into.
