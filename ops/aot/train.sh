#!/usr/bin/env bash
# Trains the JVM's AOT cache for an API image and builds the image that boots from it.
#
#   ops/aot/train.sh <untrained-image> <tag> [<tag>...]
#
# The cache is what the JVM learned loading and linking the application's classes once; a boot that maps it skips
# that work. It is learned by booting the image itself up to a refreshed context (spring.context.exit=onRefresh), and
# that boot needs a migrated database, so this script gives it a throwaway Postgres on a private network. Nothing
# here reaches a real database, provider or secret: the keys are made for the run and the keyset is the dev one.
#
# A cache only fits the JVM, classpath and flags it was trained with, so the run uses the image's own ENTRYPOINT
# flags, and the trained image only adds the cache and JDK_JAVA_OPTIONS on top. A cache the JVM refuses is logged
# and ignored: the image still boots, only slower.
set -euo pipefail

if [ "$#" -lt 2 ]; then
  echo "usage: $0 <untrained-image> <tag> [<tag>...]" >&2
  exit 64
fi
IMAGE="$1"
shift

RUN_ID="lm-aot-$$"
WORK="$(mktemp -d)"
cleanup() {
  docker rm -f "$RUN_ID-pg" >/dev/null 2>&1 || true
  docker network rm "$RUN_ID" >/dev/null 2>&1 || true
  rm -rf "$WORK"
}
trap cleanup EXIT

say() { printf '\033[36m[aot]\033[0m %s\n' "$*"; }

docker network create "$RUN_ID" >/dev/null
docker run -d --name "$RUN_ID-pg" --network "$RUN_ID" \
  -e POSTGRES_PASSWORD=postgres -e POSTGRES_DB=lightmove postgres:16-alpine >/dev/null
for _ in $(seq 1 60); do
  docker exec "$RUN_ID-pg" pg_isready -U postgres -d lightmove >/dev/null 2>&1 && break
  sleep 1
done
# The role shape of ops/dev/db.sh: the database's owner, not a superuser, so RowLevelSecurityPosture boots.
docker exec "$RUN_ID-pg" psql -U postgres -d lightmove -v ON_ERROR_STOP=1 -qc \
  "CREATE ROLE lm_app LOGIN PASSWORD 'lm' NOSUPERUSER NOBYPASSRLS; ALTER DATABASE lightmove OWNER TO lm_app;"

mkdir -p "$WORK/keys" "$WORK/out"
for key in jwt mcp; do
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$WORK/keys/$key-private.pem" 2>/dev/null
  openssl pkey -in "$WORK/keys/$key-private.pem" -pubout -out "$WORK/keys/$key-public.pem"
done
# Application Default Credentials that parse and are never used: the Vertex client is built at boot, and nothing in
# a boot that exits on refresh calls it.
printf '{"type":"authorized_user","client_id":"aot-training","client_secret":"aot-training","refresh_token":"aot-training"}' \
  >"$WORK/keys/adc.json"
chmod -R a+rwX "$WORK"

# The image's ENTRYPOINT is `java <flags> -jar /app/app.jar`; the flags are what training must share.
ENTRYPOINT=()
while IFS= read -r part; do
  [ -n "$part" ] && ENTRYPOINT+=("$part")
done < <(docker image inspect --format '{{range .Config.Entrypoint}}{{println .}}{{end}}' "$IMAGE")
if [ "${ENTRYPOINT[0]:-}" != "java" ] || [ "${ENTRYPOINT[${#ENTRYPOINT[@]}-2]}" != "-jar" ]; then
  echo "[aot] $IMAGE does not start with java ... -jar <jar>: ${ENTRYPOINT[*]}" >&2
  exit 1
fi
JVM_FLAGS=("${ENTRYPOINT[@]:1:${#ENTRYPOINT[@]}-3}")
JAR="${ENTRYPOINT[${#ENTRYPOINT[@]}-1]}"

DEV_CREDENTIAL_KEYSET='{"primaryKeyId":653769729,"key":[{"keyData":{"typeUrl":"type.googleapis.com/google.crypto.tink.AesGcmKey","value":"GiDdcDK+eD7jyE+NjJ55C7Ta4t9IgqMRKbdXgoG/+4KVfw==","keyMaterialType":"SYMMETRIC"},"status":"ENABLED","keyId":653769729,"outputPrefixType":"TINK"}]}'

boot_to_refresh() {
  local flyway="$1"
  shift
  docker run --rm --network "$RUN_ID" -v "$WORK:/work" \
    -e SPRING_DATASOURCE_URL="jdbc:postgresql://$RUN_ID-pg:5432/lightmove" \
    -e SPRING_DATASOURCE_USERNAME=lm_app \
    -e SPRING_DATASOURCE_PASSWORD=lm \
    -e DB_PASSWORD=lm \
    -e FLYWAY_ENABLED="$flyway" \
    -e MANAGEMENT_PORT=8080 \
    -e LIGHTMOVE_EMAIL_PROVIDER=log \
    -e CREDENTIAL_KEYSET="$DEV_CREDENTIAL_KEYSET" \
    -e JWT_PRIVATE_KEY_LOCATION=file:/work/keys/jwt-private.pem \
    -e JWT_PUBLIC_KEY_LOCATION=file:/work/keys/jwt-public.pem \
    -e MCP_ENABLED=true \
    -e MCP_JWT_PRIVATE_KEY_LOCATION=file:/work/keys/mcp-private.pem \
    -e MCP_JWT_PUBLIC_KEY_LOCATION=file:/work/keys/mcp-public.pem \
    -e MFA_ENABLED=true \
    -e GOOGLE_APPLICATION_CREDENTIALS=/work/keys/adc.json \
    --entrypoint java "$IMAGE" \
    "$@" "${JVM_FLAGS[@]}" -Dspring.context.exit=onRefresh -jar "$JAR"
}

say "migrating the throwaway database"
boot_to_refresh true >"$WORK/migrate.log" 2>&1 || { cat "$WORK/migrate.log" >&2; exit 1; }

# Flyway off, as on the service: the cache should hold what a deployed boot loads.
say "training the cache"
boot_to_refresh false -XX:AOTCacheOutput=/work/out/app.aot >"$WORK/train.log" 2>&1 \
  || { cat "$WORK/train.log" >&2; exit 1; }
[ -s "$WORK/out/app.aot" ] || { cat "$WORK/train.log" >&2; echo "[aot] no cache was written" >&2; exit 1; }
say "cache is $(du -h "$WORK/out/app.aot" | cut -f1)"

TAGS=()
for tag in "$@"; do TAGS+=(-t "$tag"); done
printf 'FROM %s\nCOPY --chown=root:root app.aot /app/app.aot\nENV JDK_JAVA_OPTIONS=-XX:AOTCache=/app/app.aot\n' "$IMAGE" \
  | docker build -q "${TAGS[@]}" -f - "$WORK/out" >/dev/null
say "built $*"
