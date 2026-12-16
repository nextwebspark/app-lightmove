#!/usr/bin/env bash
# The PDF converter a developer runs against: ops/pdf-converter's image, on loopback :55434, beside ops/dev/db.sh's
# Postgres. `npm run dev` starts it beside the API and web, never ahead of them, and ops/dev/api.sh points the API at
# it; `dev:db:down` removes it with the database, `dev:pdf-converter:down` alone. Nothing here is fatal: until it
# answers, Download as PDF answers DOCUMENT_PDF_UNAVAILABLE. PDF_CONVERTER=off skips it, and the API offers no PDF.
#
# Built from the same Dockerfile Cloud Run runs, on the plain -libreoffice variant of the same Gotenberg release,
# which is multi-arch: the -cloudrun one is amd64 only and would run emulated on Apple Silicon. The image is tagged
# by its Dockerfile, font list and base, so a change to any builds a new one and an unchanged tree never rebuilds.
# The first build pulls Gotenberg (~700 MB) and the fonts, a few minutes once.
set -euo pipefail

CONVERTER_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../pdf-converter" && pwd)"
CONTAINER="${PDF_CONVERTER_CONTAINER:-lm-dev-pdf-converter}"
PORT="${PDF_CONVERTER_PORT:-55434}"
BASE_IMAGE="${PDF_CONVERTER_BASE_IMAGE:-gotenberg/gotenberg:9.10.3-libreoffice@sha256:bf3efd63f83fa2ae3f9a8b422aca28984f696a31df94d3159059a1d2c296cc99}"

say() { printf '\033[35m[pdf-converter]\033[0m %s\n' "$*"; }

content_tag() {
  if command -v sha256sum >/dev/null 2>&1; then
    { cat "$CONVERTER_DIR/Dockerfile" "$CONVERTER_DIR/fonts.lock"; echo "$BASE_IMAGE"; } | sha256sum
  else
    { cat "$CONVERTER_DIR/Dockerfile" "$CONVERTER_DIR/fonts.lock"; echo "$BASE_IMAGE"; } | shasum -a 256
  fi | cut -c1-12
}

IMAGE="uncava-pdf-converter:dev-$(content_tag)"

running_image() { docker inspect -f '{{.Config.Image}}' "$CONTAINER" 2>/dev/null || true; }

up() {
  if [ "${PDF_CONVERTER:-on}" = "off" ]; then
    say "PDF_CONVERTER=off — not starting it; the API offers no document as a PDF"
    return 0
  fi
  if ! docker info >/dev/null 2>&1; then
    say "Docker is not running — skipping it; Download as PDF will answer that it is unavailable"
    return 0
  fi
  if [ "$(docker inspect -f '{{.State.Running}}' "$CONTAINER" 2>/dev/null || echo false)" = "true" ] \
      && [ "$(running_image)" = "$IMAGE" ]; then
    say "$CONTAINER already running on localhost:$PORT"
    return 0
  fi
  if ! docker image inspect "$IMAGE" >/dev/null 2>&1; then
    say "building $IMAGE from ops/pdf-converter on $BASE_IMAGE"
    if ! docker build --build-arg GOTENBERG_IMAGE="$BASE_IMAGE" -t "$IMAGE" "$CONVERTER_DIR"; then
      say "the image did not build — carrying on without it; Download as PDF will answer that it is unavailable"
      return 0
    fi
  fi
  docker rm -f "$CONTAINER" >/dev/null 2>&1 || true
  say "starting $IMAGE as $CONTAINER on localhost:$PORT"
  if ! docker run -d --name "$CONTAINER" -e PORT=3000 -p "127.0.0.1:$PORT:3000" "$IMAGE" >/dev/null; then
    say "it did not start (is :$PORT taken?) — carrying on without it"
    return 0
  fi

  for _ in $(seq 1 20); do
    if curl -fsS "http://localhost:$PORT/health" >/dev/null 2>&1; then
      say "ready on localhost:$PORT"
      return 0
    fi
    sleep 1
  done
  say "not healthy yet — the API boots regardless. Logs:"
  docker logs --tail 20 "$CONTAINER" || true
}

down() {
  docker info >/dev/null 2>&1 || return 0
  say "removing $CONTAINER (the image is kept)"
  docker rm -f "$CONTAINER" >/dev/null 2>&1 || true
}

case "${1:-up}" in
  up)   up ;;
  down) down ;;
  *)
    say "usage: ops/dev/pdf-converter.sh [up|down]"
    exit 1 ;;
esac
