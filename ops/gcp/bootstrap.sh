#!/usr/bin/env bash
#
# Everything on GCP that has to exist before the first deploy, in one idempotent script.
#
#   ./ops/gcp/bootstrap.sh
#
# Committed and re-runnable on purpose. The alternative is a paragraph in a README describing commands
# someone once typed, which is not a record of anything — six months on, nobody can say whether the
# service account really has only the roles it should, and nobody dares find out by deleting one.
#
# It does NOT create secrets' *values*. Those are generated elsewhere and pasted in (see the end of the
# run for the exact commands): a bootstrap script that mints a signing key is a bootstrap script that
# logs one.
set -euo pipefail

PROJECT="${GCP_PROJECT:-hak-talent-mapping}"
REGION="${GCP_REGION:-us-central1}"
REPO="${GITHUB_REPO:-nextwebspark/app-lightmove}"

SERVICE="lightmove"
AR_REPO="lightmove"
RUNTIME_SA="lightmove-api"
DOCUMENTS_BUCKET="${DOCUMENTS_BUCKET:-${PROJECT}-lightmove-documents}"
DEPLOY_SA="lightmove-deployer"
CONVERTER_SA="pdf-converter"
CONVERTER_NETWORK="pdf-converter"   # no NAT, no Private Google Access, every egress denied: the converter reaches nothing
CONVERTER_SUBNET_RANGE="${PDF_CONVERTER_SUBNET_RANGE:-10.200.0.0/26}"
POOL="github-pool"            # already exists, created for the other app in this project
PROVIDER="lightmove-provider" # new: the existing provider is pinned to a different repo

PROJECT_NUMBER="$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')"
RUNTIME_SA_EMAIL="${RUNTIME_SA}@${PROJECT}.iam.gserviceaccount.com"
DEPLOY_SA_EMAIL="${DEPLOY_SA}@${PROJECT}.iam.gserviceaccount.com"
CONVERTER_SA_EMAIL="${CONVERTER_SA}@${PROJECT}.iam.gserviceaccount.com"

# Secrets the running service reads. Created empty here; values added by hand (see the closing notes).
RUNTIME_SECRETS=(
    lightmove-db-password
    lightmove-jwt-private-key
    lightmove-jwt-public-key
    lightmove-mcp-jwt-private-key
    lightmove-mcp-jwt-public-key
    lightmove-resend-api-key
    lightmove-google-oauth-client-secret
    lightmove-contactout-api-key
)
# Read only by CI, never by the service. lm_migrate can create tables; the service must not be able to.
CI_SECRETS=(lightmove-flyway-password)

say() { printf '\n\033[1m▸ %s\033[0m\n' "$1"; }

# ── APIs ──────────────────────────────────────────────────────────────────────
say "Enabling APIs"
gcloud services enable \
    run.googleapis.com artifactregistry.googleapis.com secretmanager.googleapis.com \
    sqladmin.googleapis.com iamcredentials.googleapis.com storage.googleapis.com compute.googleapis.com \
    --project="$PROJECT"

# ── Artifact Registry ─────────────────────────────────────────────────────────
say "Artifact Registry"
if gcloud artifacts repositories describe "$AR_REPO" --location="$REGION" --project="$PROJECT" &>/dev/null; then
    echo "  ✓ repository '$AR_REPO' exists"
else
    gcloud artifacts repositories create "$AR_REPO" \
        --repository-format=docker --location="$REGION" --project="$PROJECT" \
        --description="LightMove application images"
fi

# Images are tagged by git SHA and never reused, so without this the repository grows without bound and
# is billed for forever. Keep the last 10; that is more rollback range than anyone has ever needed.
cat > /tmp/lm-cleanup.json <<'JSON'
[
  {
    "name": "keep-recent",
    "action": {"type": "Keep"},
    "mostRecentVersions": {"keepCount": 10}
  },
  {
    "name": "delete-old",
    "action": {"type": "Delete"},
    "condition": {"olderThan": "30d"}
  }
]
JSON
gcloud artifacts repositories set-cleanup-policies "$AR_REPO" \
    --location="$REGION" --project="$PROJECT" --policy=/tmp/lm-cleanup.json --no-dry-run
rm -f /tmp/lm-cleanup.json

# ── Service accounts ──────────────────────────────────────────────────────────
# Separate on purpose. The runtime identity is what an attacker who achieves RCE in the container inherits;
# it must not be able to deploy, and it must not be the project's default compute account, which carries
# Editor. The PDF converter has its own and grants it nothing: it parses files our users upload, so code run
# through a malicious document finds an identity that can reach no other service, bucket or secret.
say "Service accounts"
for pair in "$RUNTIME_SA:LightMove Cloud Run runtime" "$DEPLOY_SA:LightMove GitHub Actions deployer" \
        "$CONVERTER_SA:Uncava PDF converter runtime (no roles)"; do
    sa="${pair%%:*}"; desc="${pair#*:}"
    if gcloud iam service-accounts describe "${sa}@${PROJECT}.iam.gserviceaccount.com" --project="$PROJECT" &>/dev/null; then
        echo "  ✓ $sa exists"
    else
        gcloud iam service-accounts create "$sa" --display-name="$desc" --project="$PROJECT"
    fi
done

say "Runtime roles (lightmove-api)"
# cloudsql.client because the app dials Cloud SQL through the Java connector, authenticating as itself.
# The logging/monitoring roles are not optional for a custom SA: without them the service runs but is
# silent, and you debug the first incident with no logs. aiplatform.user because the assistant, the
# position document reading and the import's header mapping all call Gemini on Vertex as this SA —
# without it every call is a 403 the app swallows into "could not answer just now".
for role in roles/cloudsql.client roles/logging.logWriter roles/monitoring.metricWriter roles/aiplatform.user; do
    gcloud projects add-iam-policy-binding "$PROJECT" \
        --member="serviceAccount:${RUNTIME_SA_EMAIL}" --role="$role" --condition=None --quiet >/dev/null
    echo "  ✓ $role"
done

say "Deploy roles (lightmove-deployer)"
for role in roles/run.admin roles/artifactregistry.writer; do
    gcloud projects add-iam-policy-binding "$PROJECT" \
        --member="serviceAccount:${DEPLOY_SA_EMAIL}" --role="$role" --condition=None --quiet >/dev/null
    echo "  ✓ $role"
done

# Scoped to the runtime SA alone, not the project. This is what lets the deployer run the service *as*
# lightmove-api — and it is the whole grant. Given project-wide, it would let CI impersonate every
# service account in the project, including ones with Editor.
gcloud iam service-accounts add-iam-policy-binding "$RUNTIME_SA_EMAIL" \
    --member="serviceAccount:${DEPLOY_SA_EMAIL}" --role=roles/iam.serviceAccountUser \
    --project="$PROJECT" --quiet >/dev/null
echo "  ✓ roles/iam.serviceAccountUser on ${RUNTIME_SA} only"

# The same grant on the converter's account, so the deployer can run pdf-converter as it. Who may call the
# converter (lightmove-api, roles/run.invoker) is bound on the service by each deploy: it cannot be granted
# before the service exists.
gcloud iam service-accounts add-iam-policy-binding "$CONVERTER_SA_EMAIL" \
    --member="serviceAccount:${DEPLOY_SA_EMAIL}" --role=roles/iam.serviceAccountUser \
    --project="$PROJECT" --quiet >/dev/null
echo "  ✓ roles/iam.serviceAccountUser on ${CONVERTER_SA} only"

# ── PDF converter network ─────────────────────────────────────────────────────
# The converter parses files our users upload, so it gets a network that leads nowhere: deploys send all of its
# traffic here (Direct VPC egress, --vpc-egress=all-traffic), where there is no Cloud NAT, so no route out, no Private
# Google Access, so no Google API either, and a rule denying every egress, so not even this subnet. Nothing else runs
# in it; its logs are read from stdout by the platform, not sent. The Cloud Run service agent's default role already
# lets it attach a revision to a subnet of its own project.
say "PDF converter network (no egress)"
if gcloud compute networks describe "$CONVERTER_NETWORK" --project="$PROJECT" &>/dev/null; then
    echo "  ✓ network '$CONVERTER_NETWORK' exists"
else
    gcloud compute networks create "$CONVERTER_NETWORK" --project="$PROJECT" --subnet-mode=custom \
        --bgp-routing-mode=regional
fi
if gcloud compute networks subnets describe "$CONVERTER_NETWORK" --region="$REGION" --project="$PROJECT" &>/dev/null; then
    echo "  ✓ subnet '$CONVERTER_NETWORK' exists in $REGION"
else
    gcloud compute networks subnets create "$CONVERTER_NETWORK" --project="$PROJECT" --region="$REGION" \
        --network="$CONVERTER_NETWORK" --range="$CONVERTER_SUBNET_RANGE" --no-enable-private-ip-google-access
fi
if gcloud compute firewall-rules describe "${CONVERTER_NETWORK}-deny-all-egress" --project="$PROJECT" &>/dev/null; then
    echo "  ✓ firewall rule '${CONVERTER_NETWORK}-deny-all-egress' exists"
else
    gcloud compute firewall-rules create "${CONVERTER_NETWORK}-deny-all-egress" --project="$PROJECT" \
        --network="$CONVERTER_NETWORK" --direction=EGRESS --action=DENY --rules=all \
        --destination-ranges=0.0.0.0/0 --priority=0
fi

# ── Documents bucket ──────────────────────────────────────────────────────────
# Candidates' CVs and references. Private by construction — uniform access and public access prevention
# enforced — so no object ACL can ever expose one; the API streams every file itself. No object
# versioning: the application keeps its own, and a removed CV must not linger as a noncurrent copy.
say "Documents bucket"
if gcloud storage buckets describe "gs://${DOCUMENTS_BUCKET}" --project="$PROJECT" &>/dev/null; then
    echo "  ✓ gs://${DOCUMENTS_BUCKET} exists"
else
    gcloud storage buckets create "gs://${DOCUMENTS_BUCKET}" --project="$PROJECT" --location="$REGION" \
        --uniform-bucket-level-access --public-access-prevention
fi
# objectUser on this bucket alone: read, write and delete objects, and nothing about the bucket itself.
gcloud storage buckets add-iam-policy-binding "gs://${DOCUMENTS_BUCKET}" \
    --member="serviceAccount:${RUNTIME_SA_EMAIL}" --role=roles/storage.objectUser --quiet >/dev/null
echo "  ✓ ${RUNTIME_SA} may read and write objects in gs://${DOCUMENTS_BUCKET} — and no other bucket"

# ── Secrets ───────────────────────────────────────────────────────────────────
say "Secrets"
for secret in "${RUNTIME_SECRETS[@]}" "${CI_SECRETS[@]}"; do
    if gcloud secrets describe "$secret" --project="$PROJECT" &>/dev/null; then
        echo "  ✓ $secret exists"
    else
        gcloud secrets create "$secret" --replication-policy=automatic --project="$PROJECT"
    fi
done

# secretAccessor per secret, never project-wide. Project-wide would hand the running container every
# secret in the project — including the other application's database password, which it has no business
# being able to read.
for secret in "${RUNTIME_SECRETS[@]}"; do
    gcloud secrets add-iam-policy-binding "$secret" \
        --member="serviceAccount:${RUNTIME_SA_EMAIL}" --role=roles/secretmanager.secretAccessor \
        --project="$PROJECT" --quiet >/dev/null
done
echo "  ✓ runtime SA can read its ${#RUNTIME_SECRETS[@]} secrets — and no others"

# The Flyway password is CI's, not the service's. Granting it to the runtime SA would put a role that can
# ALTER TABLE inside the container, which is exactly what splitting the roles was for.
for secret in "${CI_SECRETS[@]}"; do
    gcloud secrets add-iam-policy-binding "$secret" \
        --member="serviceAccount:${DEPLOY_SA_EMAIL}" --role=roles/secretmanager.secretAccessor \
        --project="$PROJECT" --quiet >/dev/null
done
echo "  ✓ deployer can read lightmove-flyway-password — the runtime SA cannot"

# CI needs the app's DB password too, to smoke-test? No — it does not. It never touches it.
# CI needs cloudsql.client to run the proxy for migrations.
gcloud projects add-iam-policy-binding "$PROJECT" \
    --member="serviceAccount:${DEPLOY_SA_EMAIL}" --role=roles/cloudsql.client --condition=None --quiet >/dev/null
echo "  ✓ deployer has cloudsql.client (for the migration step)"

# ── Log Analytics ─────────────────────────────────────────────────────────────
# Per-workspace questions ("whose requests failed this week") are SQL over the request line, and no
# metric can hold them — every tenant would be its own series. Querying in the Log Analytics page costs
# nothing beyond ingestion; only a linked BigQuery dataset bills, and none is created.
# ONE-WAY: a bucket upgraded to Log Analytics cannot be downgraded.
say "Enabling Log Analytics on the _Default log bucket"
if [ "$(gcloud logging buckets describe _Default --location=global --project "$PROJECT"         --format='value(analyticsEnabled)')" = "True" ]; then
    echo "  ✓ already enabled"
else
    gcloud logging buckets update _Default --location=global --enable-analytics --project "$PROJECT" --quiet >/dev/null
    echo "  ✓ enabled"
fi

# ── Email pictures out of the request log ────────────────────────────────────
# A signature's photo and logo (/api/v1/email-images/{token}) are fetched each time a recipient opens an email. The app
# writes no line for them; Cloud Run's own request log would, URL, address and user agent included, which is a record
# of who read what when. Excluded from the _Default sink, so it is never stored.
say "Excluding email pictures from the request log"
if gcloud logging sinks describe _Default --project "$PROJECT" --format='value(exclusions[].name)' | grep -q 'email-images'; then
    echo "  ✓ already excluded"
else
    gcloud logging sinks update _Default --project "$PROJECT" --quiet \
        --add-exclusion=name=email-images,filter='httpRequest.requestUrl:"/api/v1/email-images/"' >/dev/null
    echo "  ✓ excluded"
fi

# ── Search terms and tokens out of the request log (#1494, F10) ──────────────
# The request log keeps each query string for 30 days, beyond PersonalDataLogMasker's reach. The parameter list is
# RequestLogExclusionCoverageTest's; re-running this block replaces the filter.
QUERY_TERMS_FILTER='logName:"run.googleapis.com%2Frequests" AND httpRequest.requestUrl=~"[?&](q|search|executiveQuery|name|linkedinUrl|token|t)="'
say "Excluding search terms and tokens from the request log"
if gcloud logging sinks describe _Default --project "$PROJECT" --format='value(exclusions[].name)' | grep -q 'query-terms'; then
    gcloud logging sinks update _Default --project "$PROJECT" --quiet \
        --update-exclusion=name=query-terms,filter="$QUERY_TERMS_FILTER" >/dev/null
    echo "  ✓ filter refreshed"
else
    gcloud logging sinks update _Default --project "$PROJECT" --quiet \
        --add-exclusion=name=query-terms,filter="$QUERY_TERMS_FILTER" >/dev/null
    echo "  ✓ excluded"
fi

# ── Tokens in the path out of the request log (#1505) ───────────────────────
# A privacy link carries its token in the path: the SPA page (/privacy/{token}) and its API calls, the stop link among
# them. Anchored after the host, so a staff route ending in /privacy is kept. The routes are
# RequestLogExclusionCoverageTest's; re-running this block replaces the filter.
PATH_TOKENS_FILTER='logName:"run.googleapis.com%2Frequests" AND httpRequest.requestUrl=~"^https?://[^/]+/(privacy|api/v1/privacy/links)/"'
say "Excluding tokens in the path from the request log"
if gcloud logging sinks describe _Default --project "$PROJECT" --format='value(exclusions[].name)' | grep -q 'path-tokens'; then
    gcloud logging sinks update _Default --project "$PROJECT" --quiet \
        --update-exclusion=name=path-tokens,filter="$PATH_TOKENS_FILTER" >/dev/null
    echo "  ✓ filter refreshed"
else
    gcloud logging sinks update _Default --project "$PROJECT" --quiet \
        --add-exclusion=name=path-tokens,filter="$PATH_TOKENS_FILTER" >/dev/null
    echo "  ✓ excluded"
fi

# ── Workload Identity Federation ──────────────────────────────────────────────
# Keyless GitHub → GCP. No JSON service-account key is ever created, so there is none to leak, rotate,
# or find in a GitHub secret three years from now.
say "Workload Identity Federation"
if ! gcloud iam workload-identity-pools describe "$POOL" --location=global --project="$PROJECT" &>/dev/null; then
    gcloud iam workload-identity-pools create "$POOL" --location=global \
        --display-name="GitHub Actions" --project="$PROJECT"
fi

# A NEW provider rather than relaxing the existing one. The pool's current provider is pinned to
# another repository's deploys; widening its condition to fit this repo would put that service one typo
# away from breaking. Providers are free.
if gcloud iam workload-identity-pools providers describe "$PROVIDER" \
        --workload-identity-pool="$POOL" --location=global --project="$PROJECT" &>/dev/null; then
    echo "  ✓ provider '$PROVIDER' exists"
else
    gcloud iam workload-identity-pools providers create-oidc "$PROVIDER" \
        --workload-identity-pool="$POOL" --location=global --project="$PROJECT" \
        --display-name="LightMove (app-lightmove)" \
        --issuer-uri="https://token.actions.githubusercontent.com" \
        --attribute-mapping="google.subject=assertion.sub,attribute.repository=assertion.repository" \
        --attribute-condition="assertion.repository == '${REPO}'"
fi

# Only this repository may impersonate the deployer. Without the condition above AND this binding, any
# GitHub repository in the world could mint a token for this pool.
gcloud iam service-accounts add-iam-policy-binding "$DEPLOY_SA_EMAIL" \
    --role=roles/iam.workloadIdentityUser --project="$PROJECT" --quiet \
    --member="principalSet://iam.googleapis.com/projects/${PROJECT_NUMBER}/locations/global/workloadIdentityPools/${POOL}/attribute.repository/${REPO}" >/dev/null
echo "  ✓ only ${REPO} may impersonate ${DEPLOY_SA}"

# ── What is left for a human ──────────────────────────────────────────────────
cat <<EOF

────────────────────────────────────────────────────────────────────────────────
Done. Three things remain, and all three are deliberately manual.

1. GitHub repository variables (Settings → Secrets and variables → Actions → Variables):

     GCP_PROJECT               ${PROJECT}
     GCP_WIF_PROVIDER          projects/${PROJECT_NUMBER}/locations/global/workloadIdentityPools/${POOL}/providers/${PROVIDER}
     GCP_DEPLOY_SA             ${DEPLOY_SA_EMAIL}
     GCP_RUNTIME_SA            ${RUNTIME_SA_EMAIL}

   Optional, and each one unlocks a feature rather than being required to deploy:

     EMAIL_PROVIDER            'resend' once a sending domain is verified (default: 'log')
     EMAIL_FROM                noreply@<your-domain>
     EMAIL_PRIVACY_FROM        a separate sender for privacy notices and consent emails, on a domain verified
                               in Resend (blank: EMAIL_FROM)
     PUBLIC_BASE_URL           https://<custom domain>, once one is mapped (README, "Custom domain")
     GOOGLE_OAUTH_CLIENT_ID    enables the "Continue with Google" button
     TRUSTED_PROXY_COUNT       see the README — measure it, do not guess it (default: 0)
     BILLING_ENABLED           'true' takes payment through Stripe once lightmove-stripe-secret-key and
                               lightmove-stripe-webhook-secret exist, with the STRIPE_PRICE_* variables deploy.yml names
     PDF_CONVERTER_ENABLED     'true' builds and deploys the private pdf-converter service beside the API, and points
                               the API at it (Download as PDF); needs the ${CONVERTER_SA} account and the
                               ${CONVERTER_NETWORK} network made above, without which the deploy fails

   Variables, not secrets — none of these is one. A WIF provider path is not a credential; treating
   public identifiers as secrets only teaches people that the secrets list is full of things that
   do not matter.

2. Secret values. The JWT keypair is generated ONCE, on your machine, and never in CI:

     openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem
     openssl rsa -pubout -in private.pem -out public.pem

     gcloud secrets versions add lightmove-jwt-private-key --data-file=private.pem
     gcloud secrets versions add lightmove-jwt-public-key  --data-file=public.pem
     shred -u private.pem public.pem     # they are in Secret Manager now; a second copy is a second leak

     gcloud secrets versions add lightmove-db-password     --data-file=-   # lm_app
     gcloud secrets versions add lightmove-flyway-password --data-file=-   # lm_migrate (create-migrate-role.sh)

   Losing the private key signs everyone out — access tokens live 15 minutes and refresh tokens are in
   the database, so nothing is lost but sessions. Leaking it lets anyone mint tokens for any user.

   The MCP server's access tokens are signed by a keypair of their own, so a session key can never mint
   one and an MCP token can never open the app. Made the same way, and needed only once MCP_ENABLED=true:

     openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out mcp-private.pem
     openssl rsa -pubout -in mcp-private.pem -out mcp-public.pem

     gcloud secrets versions add lightmove-mcp-jwt-private-key --data-file=mcp-private.pem
     gcloud secrets versions add lightmove-mcp-jwt-public-key  --data-file=mcp-public.pem
     shred -u mcp-private.pem mcp-public.pem

3. The database roles, if you have not already:

     ./ops/cloudsql/create-migrate-role.sh
     gcloud sql connect bright-gcc --user=postgres --database=lightmove < ops/cloudsql/harden.sql

Then push to main. .github/workflows/deploy.yml does the rest.
────────────────────────────────────────────────────────────────────────────────
EOF
