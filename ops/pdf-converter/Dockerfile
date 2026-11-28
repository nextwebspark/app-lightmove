# The PDF converter: Gotenberg's LibreOffice-only image plus the fonts Word templates name. A private Cloud Run
# service the API calls with an ID token (README, "The PDF converter"; docs/candidate-documents.md, "PDF download").
#
#   docker build -t pdf-converter ops/pdf-converter                         # what Cloud Run runs (amd64)
#   ops/dev/pdf-converter.sh up                                              # a laptop's, on the multi-arch variant
#
# The default is the -cloudrun variant, amd64 only, which listens on Cloud Run's $PORT, starts LibreOffice with the
# container and logs in Cloud Logging's fields. ops/dev/pdf-converter.sh builds on the plain -libreoffice variant of
# the same release, which is multi-arch and listens on 3000. Neither variant holds Chromium, so the HTML and URL
# routes do not exist at all.
#
# Both are pinned by digest as well as tag, so a re-pushed tag never changes what is built; the Security workflow's
# "PDF converter image" job scans the result. 9.10.3 ships LibreOffice 26.8.3 (Debian trixie-backports), past the
# 24.8.4 that fixed CVE-2024-12425/12426. Gotenberg's own profile blocks links from untrusted documents and never
# updates them, so a document's linked images, INCLUDEPICTURE/INCLUDETEXT fields and section links are not fetched;
# GotenbergPdfConverterContainerTest proves it against a listener the container can reach.
#
# No BuildKit-only syntax: Cloud Build's classic builder and Testcontainers build this file too.
ARG GOTENBERG_IMAGE=gotenberg/gotenberg:9.10.3-libreoffice-cloudrun@sha256:3586d129b559cb91d46c7a3ed33346e85e636b1c90471e2802c74f25e69dce33
FROM ${GOTENBERG_IMAGE}

ARG GOOGLE_FONTS_COMMIT=5bb28733cec313b63fbd415b574b5ae35c8aa8b8

USER root

COPY fonts.lock /tmp/fonts.lock

# Carlito and Caladea (Calibri's and Cambria's metrics), Liberation and Noto come with the base image: the build fails
# if a release drops one. Open Sans, Poppins and Arbutus Slab come from google/fonts at one commit, each file checked
# against fonts.lock, with each family's OFL licence beside it.
RUN set -eu; \
    for font in 'Carlito-*' 'Caladea-*' 'LiberationSans-*' 'NotoSans*'; do \
        find /usr/share/fonts -name "$font" | grep -q . || { echo "the base image no longer ships $font" >&2; exit 1; }; \
    done; \
    target=/usr/local/share/fonts/uncava; \
    mkdir -p "$target"; \
    while read -r sha256 name path; do \
        case "$sha256" in ''|'#'*) continue ;; esac; \
        curl -fsSLg --proto '=https' --tlsv1.2 -o "$target/$name" \
            "https://raw.githubusercontent.com/google/fonts/${GOOGLE_FONTS_COMMIT}/${path}"; \
        echo "$sha256  $target/$name" | sha256sum -c --quiet -; \
    done < /tmp/fonts.lock; \
    chmod 644 "$target"/*; \
    rm /tmp/fonts.lock; \
    if command -v fc-cache >/dev/null; then fc-cache -f; fi

USER gotenberg

# Nothing fetched on a caller's behalf (no download-from, no webhooks: no request can make the service reach out),
# a request cut off at 45s, below the API's read timeout and Cloud Run's 60s, and a body no larger than Cloud Run's
# HTTP/1 ceiling. An unknown flag stops the container, so a deploy with a typo never takes traffic.
CMD ["gotenberg", \
     "--api-timeout=45s", \
     "--api-body-limit=32MB", \
     "--api-disable-download-from=true", \
     "--webhook-disable=true", \
     "--libreoffice-auto-start=true"]
