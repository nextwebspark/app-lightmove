#!/usr/bin/env bash
#
# Build, push and deploy the PDF converter (ops/pdf-converter) from a laptop, and let the API's identity call it. Same
# image, flags and grants as .github/workflows/deploy.yml; ops/gcp/bootstrap.sh must have created its service account.
#
#   GCP_PROJECT=<project> GCP_REGION=<region> ./ops/gcp/pdf-converter.sh             # build, deploy, grant, check
#   GCP_PROJECT=<project> GCP_REGION=<region> ./ops/gcp/pdf-converter.sh --dry-run   # print what it would do
#
# Neither has a default: the converter belongs in the API's own project and region, wherever the EU migration has
# put them. Deploy the API after it (ops/gcp/deploy.sh reads this service's URL) so the API learns where it is.
#
# Private by IAM, not by network: the API has no VPC, so ingress cannot be `internal` and the service keeps a public
# run.app URL that answers 403 to anyone without an ID token from an invoker. Its own service account holds no role,
# and every packet it sends goes into bootstrap.sh's pdf-converter network, which leads nowhere.
set -euo pipefail

PROJECT="${GCP_PROJECT:?Set GCP_PROJECT to the API's project}"
REGION="${GCP_REGION:?Set GCP_REGION to the API's region}"
SERVICE="${PDF_CONVERTER_SERVICE:-pdf-converter}"
AR_REPO="${AR_REPO:-lightmove}"
CONVERTER_SA="${PDF_CONVERTER_SA:-pdf-converter@${PROJECT}.iam.gserviceaccount.com}"
API_SA="${API_RUNTIME_SA:-lightmove-api@${PROJECT}.iam.gserviceaccount.com}"
NETWORK="${PDF_CONVERTER_NETWORK:-pdf-converter}"

dry_run=false
[[ "${1:-}" == "--dry-run" ]] && dry_run=true

SHA="$(git rev-parse --short HEAD)"
[[ -n "$(git status --porcelain -- ops/pdf-converter)" ]] && SHA="${SHA}-dirty"
IMAGE="${REGION}-docker.pkg.dev/${PROJECT}/${AR_REPO}/${SERVICE}:${SHA}"

say() { printf '\n\033[1m▸ %s\033[0m\n' "$1"; }
die() { printf '\n\033[31m✗ %s\033[0m\n' "$1" >&2; exit 1; }

say "Preflight"
gcloud iam service-accounts describe "$CONVERTER_SA" --project="$PROJECT" &>/dev/null \
    || die "The converter's service account is missing. Run ops/gcp/bootstrap.sh first."
gcloud iam service-accounts describe "$API_SA" --project="$PROJECT" &>/dev/null \
    || die "The API's runtime service account is missing. Run ops/gcp/bootstrap.sh first."
echo "  ✓ both service accounts exist"
gcloud compute networks subnets describe "$NETWORK" --region="$REGION" --project="$PROJECT" &>/dev/null \
    || die "The converter's no-egress network is missing. Run ops/gcp/bootstrap.sh first."
echo "  ✓ the ${NETWORK} network exists, with nowhere to go"

if $dry_run; then
    echo
    echo "  image     ${IMAGE}"
    echo "  service   ${SERVICE} in ${PROJECT} / ${REGION}, running as ${CONVERTER_SA}"
    echo "  invoker   ${API_SA}"
    echo "  egress    all of it into ${NETWORK} (no NAT, every egress denied)"
    echo
    exit 0
fi

# ── Build ─────────────────────────────────────────────────────────────────────
# The -cloudrun base is amd64 only. USE_CLOUD_BUILD=true builds on Cloud Build's amd64 workers instead of under QEMU.
say "Build and push  ${IMAGE}"
if [ "${USE_CLOUD_BUILD:-false}" = "true" ]; then
    gcloud builds submit --project "$PROJECT" --tag "$IMAGE" ops/pdf-converter
else
    gcloud auth configure-docker "${REGION}-docker.pkg.dev" --quiet >/dev/null
    docker build --platform linux/amd64 -t "$IMAGE" ops/pdf-converter
    docker push "$IMAGE"
fi

# ── Deploy ────────────────────────────────────────────────────────────────────
# LibreOffice converts one document at a time per instance, so concurrency 4 queues a few behind it and a burst
# scales out instead. 2Gi because Gotenberg asks for at least 1Gi and a large Word file needs the headroom; min 0,
# since a download can pay a few seconds of cold start. 60s outlasts the image's own --api-timeout=45s. All egress
# into the no-egress network: a document LibreOffice is tricked into fetching for finds no route out.
say "Deploy ${SERVICE}"
gcloud run deploy "$SERVICE" \
    --project "$PROJECT" \
    --region "$REGION" \
    --image "$IMAGE" \
    --service-account "$CONVERTER_SA" \
    --no-allow-unauthenticated \
    --ingress all \
    --network "$NETWORK" --subnet "$NETWORK" --vpc-egress all-traffic \
    --min-instances 0 --max-instances 3 \
    --cpu 1 --memory 2Gi --cpu-boost \
    --concurrency 4 \
    --timeout 60s

# The one caller. Idempotent, so every deploy re-asserts it.
gcloud run services add-iam-policy-binding "$SERVICE" --project "$PROJECT" --region "$REGION" \
    --member "serviceAccount:${API_SA}" --role roles/run.invoker --quiet >/dev/null
echo "  ✓ ${API_SA} may invoke ${SERVICE}, and nobody else"

URL="$(gcloud run services describe "$SERVICE" --project "$PROJECT" --region "$REGION" --format='value(status.url)')"

# ── Prove it is shut ──────────────────────────────────────────────────────────
say "Smoke test"
case "$(curl -s -o /dev/null -w '%{http_code}' "$URL/health")" in
    401|403) echo "  ✓ ${URL} refuses a caller with no ID token" ;;
    *) die "${URL}/health answered an anonymous caller. Check --no-allow-unauthenticated." ;;
esac

cat <<EOF

────────────────────────────────────────────────────────────────────────────────
  ${SERVICE} is at ${URL}

  The API reaches it with PDF_CONVERTER_URL=${URL} and PDF_CONVERTER_AUDIENCE=${URL}.
  ops/gcp/deploy.sh and deploy.yml set both; redeploy the API if it predates this service.
────────────────────────────────────────────────────────────────────────────────
EOF
