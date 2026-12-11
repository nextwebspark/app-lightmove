#!/usr/bin/env bash
# Boots the API against the local Docker Postgres from ops/dev/db.sh. This is what `npm run dev` runs.
#
# Three of the assignments below are load-bearing, and each one is a trap someone has already hit:
#
#   SPRING_DATASOURCE_URL carries a host, which is what bypasses the Cloud SQL socket-factory URL in
#   application.yml — no ADC login, no shared database. Environment variables outrank profile files,
#   so this wins over application-local.yml without editing it. (Same mechanism as e2e/stack/up.sh.)
#
#   DB_PASSWORD is not redundant with SPRING_DATASOURCE_PASSWORD. application.yml has
#   `password: ${DB_PASSWORD}` with NO default, so a clone with no application-local.yml dies on an
#   unresolved placeholder while assembling the property — before Spring ever looks at the override.
#
#   LIGHTMOVE_EMAIL_PROVIDER=log is not optional. application-local.yml pins `provider: resend` with a
#   live API key *literally* rather than through the ${EMAIL_PROVIDER} placeholder, so only the full
#   property path outranks it. Without this, every signup against your empty local database mails a
#   real person.
#
# The profile stays `local` rather than `e2e`: it holds your OAuth client credentials, logback-spring
# keeps human-readable output there so emailed verification links are legible in the console, and
# JwtConfig only lets local/dev/test mint their own signing keypair.
set -euo pipefail

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
PG_PORT="${PG_PORT:-55433}"

# A dev-only key-encryption key for the secrets the app stores (core/crypto), the same one the tests use. It
# protects nothing real; a deployment's own comes from Secret Manager. The suppression list's HMAC keyset beside it.
DEV_SUPPRESSION_KEYSET='{"primaryKeyId":31013455,"key":[{"keyData":{"typeUrl":"type.googleapis.com/google.crypto.tink.HmacPrfKey","value":"EgIIAxogNW7n0Y4IR7YVIIa+pBH3RFlacGOjmxrNWT/yv57Gs9E=","keyMaterialType":"SYMMETRIC"},"status":"ENABLED","keyId":31013455,"outputPrefixType":"RAW"}]}'
DEV_CREDENTIAL_KEYSET='{"primaryKeyId":653769729,"key":[{"keyData":{"typeUrl":"type.googleapis.com/google.crypto.tink.AesGcmKey","value":"GiDdcDK+eD7jyE+NjJ55C7Ta4t9IgqMRKbdXgoG/+4KVfw==","keyMaterialType":"SYMMETRIC"},"status":"ENABLED","keyId":653769729,"outputPrefixType":"TINK"}]}'

# The GDPR switches start off (deploy.yml). Turn them on with
#   DATA_PROTECTION_ENABLED=true SUPPRESSION_LIST_ENABLED=true npm run dev
# and add PRIVACY_STANDARD_NOTICE_ENABLED=true for Uncava's standard privacy notice (V285).
# SUPPRESSION_LIST_ENABLED mounts the dev keyset here, as it mounts the secret in a deployment.
SUPPRESSION_LIST_ENABLED="${SUPPRESSION_LIST_ENABLED:-false}"
if [ "$SUPPRESSION_LIST_ENABLED" = "true" ]; then
  SUPPRESSION_KEYSET="${SUPPRESSION_KEYSET:-$DEV_SUPPRESSION_KEYSET}"
fi

# The converter ops/dev/pdf-converter.sh runs: plain http on loopback, so no audience and no ID token.
# PDF_CONVERTER=off leaves the URL blank, and no document is offered as a PDF.
if [ "${PDF_CONVERTER:-on}" != "off" ]; then
  PDF_CONVERTER_URL="${PDF_CONVERTER_URL:-http://127.0.0.1:${PDF_CONVERTER_PORT:-55434}}"
fi

cd "$REPO_DIR/apps/api"
exec env \
  SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:$PG_PORT/lightmove" \
  SPRING_DATASOURCE_USERNAME=lm_app \
  SPRING_DATASOURCE_PASSWORD=lm \
  DB_PASSWORD=lm \
  LIGHTMOVE_EMAIL_PROVIDER=log \
  CREDENTIAL_KEYSET="${CREDENTIAL_KEYSET:-$DEV_CREDENTIAL_KEYSET}" \
  SUPPRESSION_KEYSET="${SUPPRESSION_KEYSET:-}" \
  MCP_ENABLED="${MCP_ENABLED:-true}" \
  MFA_ENABLED="${MFA_ENABLED:-true}" \
  DATA_PROTECTION_ENABLED="${DATA_PROTECTION_ENABLED:-false}" \
  PRIVACY_STANDARD_NOTICE_ENABLED="${PRIVACY_STANDARD_NOTICE_ENABLED:-false}" \
  RETENTION_ENABLED="${RETENTION_ENABLED:-false}" \
  PDF_CONVERTER_URL="${PDF_CONVERTER_URL:-}" \
  PDF_CONVERTER_AUDIENCE= \
  ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
