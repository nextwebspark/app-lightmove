#!/usr/bin/env bash
# Confidential report test bed, for the LOCAL stack only: `npm run dev:db:seed-confidential-report`.
#
# Needs `npm run dev` running (V279 or later applied) on :8080 with its container. Founds a workspace,
# "Report Test Firm", with an admin and a seated researcher, one position (Chief Financial Officer) with a scorecard,
# and three fictional candidates chosen so each branch of the report is hit:
#   Margot Ellery  — everything: photo, CV, reference, scores, report text, notes, a recorded call, citizenship, package
#   Selma Rahal    — the record and a recorded call disagree on location and notice (pick-one), no motivation written
#   Tariq Nasser   — name and title only (sections drop out, "Needs input", no CV)
# then uploads the Word templates in TEMPLATES (colon-separated; default ops/dev/report-templates/*.docx) so the AI reads them.
# Publishing and confirming those templates is left to you (or to whoever tests the admin screens).
#
# Re-runnable only as a new set: the emails are fixed, so a second run stops. SEED_TAG=2 makes another set.
# Everything uploaded stays in the local database and .data; nothing is copied into the repository.
set -euo pipefail

API=${API:-http://localhost:8080/api/v1}
PG_CONTAINER=${PG_CONTAINER:-lm-dev-pg}
PASSWORD=${SEED_PASSWORD:-Report-Demo-2026!}
TAG=${SEED_TAG:-}
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
JAR=$(mktemp)
WORK=$(mktemp -d)
trap 'rm -rf "$JAR" "$WORK"' EXIT

say() { printf '\033[36m[seed-report-test]\033[0m %s\n' "$*"; }
sql() { docker exec -i "$PG_CONTAINER" psql -U postgres -d lightmove -qtA -v ON_ERROR_STOP=1 "$@"; }

docker ps --format '{{.Names}}' | grep -qx "$PG_CONTAINER" || { say "$PG_CONTAINER is not running — run \`npm run dev\` first"; exit 1; }
curl -s -c "$JAR" -b "$JAR" "$API/auth/csrf" >/dev/null || { say "no API on $API — run \`npm run dev\` first"; exit 1; }
[ "$(sql -c "select count(*) from flyway_schema_history where version = '279'")" = "1" ] \
  || { say "V279 is not applied — restart \`npm run dev\` on main"; exit 1; }
XSRF=$(awk '/XSRF-TOKEN/{print $7}' "$JAR")

call() {
  local method=$1 path=$2 token=$3 body=${4:-}
  local args=(-sS --fail-with-body -c "$JAR" -b "$JAR" -X "$method" "$API$path" -H "X-XSRF-TOKEN: $XSRF" -H 'Content-Type: application/json')
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$body" ] && args+=(-d "$body")
  curl_checked "$method $path" "${args[@]}"
}
curl_checked() { # curl_checked WHAT curl-args... — the answer on stdout; a refusal's body on stderr, then stop
  local what=$1 out; shift
  out=$(curl "$@") || { printf '\033[31m[seed-report-test] %s refused:\033[0m %s\n' "$what" "$out" >&2; exit 1; }
  printf '%s' "$out"
}
upload() { # upload METHOD PATH TOKEN curl -F args...
  local method=$1 path=$2 token=$3; shift 3
  curl_checked "$method $path" -sS --fail-with-body -c "$JAR" -b "$JAR" -X "$method" "$API$path" \
    -H "X-XSRF-TOKEN: $XSRF" -H "Authorization: Bearer $token" "$@"
}
field() { python3 -I -c 'import json,sys; v=json.load(sys.stdin); [v:=v[k] for k in sys.argv[1].split(".")]; print(v)' "$1"; }

ADMIN="report-admin${TAG}@example.com"
RESEARCHER="report-researcher${TAG}@example.com"

[ "$(sql -c "select count(*) from app_lm_user where email = '$ADMIN'")" = "0" ] \
  || { say "$ADMIN already exists — this seed was run; use SEED_TAG=2 (or \`npm run dev:db:reset\`) for another set"; exit 1; }

account() {
  call POST /auth/signup "" "{\"fullName\":\"$1\",\"email\":\"$2\",\"password\":\"$PASSWORD\",\"termsAccepted\":true}" >/dev/null
  sql -c "update app_lm_user set status = 'ACTIVE', email_verified_at = now() where email = '$2'"
}
login() { call POST /auth/login "" "{\"email\":\"$1\",\"password\":\"$PASSWORD\"}" | field accessToken; }

say "files"
python3 -I - "$WORK" <<'PY'
import struct, sys, zlib, zipfile
from xml.sax.saxutils import escape

work = sys.argv[1]

def png(path, w, h):
    rows = bytearray()
    for y in range(h):
        rows.append(0)
        for x in range(w):
            inside = 20 <= x < 140 and 20 <= y < h - 20
            rows += bytes((255, 255, 255)) if (inside and (x // 12 + y // 12) % 2 == 0) else bytes((15, 92, 99))
    def chunk(tag, data):
        body = tag + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) \
        + chunk(b"IDAT", zlib.compress(bytes(rows))) + chunk(b"IEND", b"")
    open(path, "wb").write(data)

def docx(path, paragraphs):
    body = ""
    for style, text in paragraphs:
        props = '<w:pPr><w:pStyle w:val="%s"/></w:pPr>' % style if style else ""
        body += '<w:p>%s<w:r><w:t xml:space="preserve">%s</w:t></w:r></w:p>' % (props, escape(text))
    document = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document xmlns:w='
                '"http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>%s</w:body></w:document>' % body)
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("[Content_Types].xml", '<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>')
        z.writestr("_rels/.rels", '<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>')
        z.writestr("word/document.xml", document)

def pdf(path, lines):
    stream = "BT /F1 12 Tf 56 780 Td 16 TL\n" + "\n".join(
        "(%s) Tj T*" % l.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)") for l in lines) + "\nET"
    objs = [b"<</Type/Catalog/Pages 2 0 R>>", b"<</Type/Pages/Kids[3 0 R]/Count 1>>",
            b"<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Contents 4 0 R/Resources<</Font<</F1 5 0 R>>>>>>",
            b"<</Length %d>>\nstream\n%s\nendstream" % (len(stream), stream.encode("latin-1", "replace")),
            b"<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>"]
    out = bytearray(b"%PDF-1.4\n")
    offsets = []
    for i, o in enumerate(objs, 1):
        offsets.append(len(out))
        out += b"%d 0 obj\n%s\nendobj\n" % (i, o)
    xref = len(out)
    out += b"xref\n0 %d\n0000000000 65535 f \n" % (len(objs) + 1)
    for off in offsets:
        out += b"%010d 00000 n \n" % off
    out += b"trailer\n<</Size %d/Root 1 0 R>>\nstartxref\n%d\n%%%%EOF\n" % (len(objs) + 1, xref)
    open(path, "wb").write(out)

png(work + "/logo.png", 900, 240)
png(work + "/photo.png", 800, 1000)

docx(work + "/cv_margot.docx", [
    ("Title", "Margot Ellery"),
    (None, "Group Finance Director | Dubai, United Arab Emirates"),
    (None, "margot.ellery@mail.example | +971 50 123 4567"),
    ("Heading1", "Profile"),
    (None, "Finance leader with 18 years across banking, listed holding companies and private equity-backed groups in the "
           "Gulf. Has run treasury, capital markets and M&A for groups with revenues above USD 4 billion."),
    ("Heading1", "Experience"),
    ("Heading2", "Harbourline Holdings, Dubai | Group Finance Director | 2020 - present"),
    (None, "Owns finance, treasury, tax and investor relations for a diversified holding company with 14 operating companies."),
    (None, "- Refinanced USD 1.2 billion of group debt in 2022, cutting the average margin by 85 basis points."),
    (None, "- Led the acquisition and integration of three regional logistics businesses between 2021 and 2024."),
    (None, "- Built the group's first consolidated planning calendar and reduced the month-end close from 14 days to 6."),
    ("Heading2", "Al Rostamani Group, Abu Dhabi | Head of Corporate Finance | 2015 - 2020"),
    (None, "Ran capital allocation, bank relationships and the group's bond programme."),
    (None, "- Raised a USD 500 million sukuk, the group's first public issuance."),
    (None, "- Introduced return-on-capital hurdles that retired six under-performing investments."),
    ("Heading2", "First Gulf Advisory, Dubai | Senior Manager, Transaction Services | 2010 - 2015"),
    (None, "Advised on 22 transactions in financial services and industrials, from due diligence to completion."),
    ("Heading1", "Education"),
    (None, "MBA, London Business School, 2010"),
    (None, "BSc Accounting and Finance, American University of Sharjah, 2006"),
    ("Heading1", "Training and certifications"),
    (None, "Chartered Financial Analyst (CFA), 2012"),
    (None, "Strategic Finance for Boards, INSEAD, 2022"),
    ("Heading1", "Languages"),
    (None, "English (fluent), Arabic (native), French (conversational)"),
])
docx(work + "/cv_selma.docx", [
    ("Title", "Selma Rahal"),
    (None, "Deputy Chief Financial Officer | Dubai, United Arab Emirates"),
    ("Heading1", "Experience"),
    ("Heading2", "Najm Industrial Group, Dubai | Deputy Chief Financial Officer | 2019 - present"),
    (None, "Deputy to the CFO of a manufacturing group with five plants in the GCC."),
    (None, "- Delivered a working-capital programme that released AED 310 million of cash in 18 months."),
    ("Heading2", "Emirates Capital Bank, Dubai | Director, Corporate Banking | 2012 - 2019"),
    (None, "Covered industrial and trading clients with facilities of up to AED 800 million."),
    ("Heading1", "Education"),
    (None, "MSc Finance, University of Manchester, 2011"),
    ("Heading1", "Languages"),
    (None, "Arabic (native), English (fluent)"),
])
pdf(work + "/reference_margot.pdf", [
    "Reference for Margot Ellery", "", "Given by Omar Haddad, Chairman, Harbourline Holdings", "",
    "Margot joined us as Group Finance Director in 2020 and has been the most important", "hire we made in that decade.",
    "She refinanced the group, led three acquisitions and earned the confidence of our banks.", "",
    "I recommend her without reservation."])
pdf(work + "/reference_selma.pdf", [
    "Reference for Selma Rahal", "", "Given by Khalid Mansoori, CFO, Najm Industrial Group", "",
    "Selma is a rigorous deputy who runs the day-to-day finance function.", "She is ready for a CFO role."])
PY

say "accounts"
account "Yara Haddad" "$ADMIN"
[ "$(sql -c "select count(*) from app_lm_user where email = '$ADMIN'")" = "1" ] \
  || { say "the API on $API is not using $PG_CONTAINER (is \`npm run dev:cloud\` running?) — stopped"; exit 1; }
account "Rex Researcher" "$RESEARCHER"
AT=$(login "$ADMIN")
call PATCH /auth/me "$AT" '{"fullName":"Yara Haddad","title":"Managing Partner","locale":"en","phone":"+971 4 555 0100"}' >/dev/null
WS=$(call POST /onboarding/workspace "$AT" "{\"mode\":\"COMPANY\",\"name\":\"Report Test Firm$TAG\"}" | field workspace.id)
sql <<SQL
WITH member AS (
  INSERT INTO app_lm_workspace_member (workspace_id, user_id, status, joined_at)
  SELECT '$WS', id, 'ACTIVE', now() FROM app_lm_user WHERE email = '$RESEARCHER'
  RETURNING id)
INSERT INTO app_lm_workspace_member_role (member_id, role_id, role_scope)
SELECT member.id, role.id, 'WORKSPACE' FROM member, app_lm_role role WHERE role.name = 'MEMBER' AND role.scope = 'WORKSPACE';
UPDATE app_lm_user SET last_workspace_id = '$WS' WHERE email IN ('$ADMIN', '$RESEARCHER');
SQL
AT=$(login "$ADMIN")
ADMIN_ID=$(sql -c "select id from app_lm_user where email = '$ADMIN'")
call PUT /workspace/ai-controls "$AT" '{"draftAssessments":true,"enrichAutomatically":false}' >/dev/null

say "branding"
call PUT /report-settings "$AT" '{"accentColour":"#0F5C63","showCreditLine":true}' >/dev/null
upload PUT /report-settings/print-logo "$AT" -F "file=@$WORK/logo.png;type=image/png" >/dev/null

say "position and scorecard"
CLIENT=$(call POST /clients "$AT" '{"customName":"Group Finance"}' | field id)
PROJECT=$(call POST /projects "$AT" "{\"clientId\":\"$CLIENT\",\"positionTitle\":\"Chief Financial Officer\"}" | field id)
RESEARCHER_MEMBER=$(sql -c "select m.id from app_lm_workspace_member m join app_lm_user u on u.id = m.user_id where u.email = '$RESEARCHER' and m.workspace_id = '$WS'")
call PUT "/projects/$PROJECT/members/$RESEARCHER_MEMBER" "$AT" '{"role":"RESEARCHER"}' >/dev/null
call PUT "/projects/$PROJECT/position/competencies" "$AT" '{
  "technical":[
    {"name":"Financial strategy","description":"Sets and defends the group financial plan and capital allocation.","weight":40},
    {"name":"Capital markets","description":"Raises debt and equity, and manages bank and investor relationships.","weight":35},
    {"name":"M&A integration","description":"Executes acquisitions and brings them into the group.","weight":25}],
  "behavioural":[
    {"name":"Board influence","description":"Holds the board and chairman through hard decisions.","weight":40},
    {"name":"Team leadership","description":"Builds and develops a senior finance team.","weight":35},
    {"name":"Commercial judgement","description":"Weighs risk and return as the business would.","weight":25}],
  "technicalShare":60}' >/dev/null

say "candidates"
CANDIDATES="/projects/$PROJECT/candidates"
MARGOT=$(call POST "$CANDIDATES" "$AT" '{"fullName":"Margot Ellery","title":"Group Finance Director","employerName":"Harbourline Holdings",
  "locationCity":"Dubai","locationCountry":"United Arab Emirates","yearsExperience":18,"languages":["English","Arabic","French"],
  "emails":[{"value":"m.ellery@harbourline.example","kind":"work","primary":true},{"value":"margot.ellery@mail.example","kind":"personal"}],
  "phones":[{"value":"+971501234567","kind":"personal","primary":true}],
  "career":[{"company":"Harbourline Holdings","title":"Group Finance Director","period":"2020 - present","location":"Dubai"},
            {"company":"Al Rostamani Group","title":"Head of Corporate Finance","period":"2015 - 2020","location":"Abu Dhabi"}],
  "compensation":{"currency":"AED","baseSalary":1450000,"bonus":600000,"allowances":240000,"longTermIncentive":400000,"noticePeriod":"3 months",
    "expectations":{"expectedBaseSalary":1700000,"expectedTotalPackage":2800000,"expectedPackageNote":"Open on structure if the long-term plan is meaningful.",
                    "mobility":"region","mobilityNote":"Would consider Riyadh for the right group.","availableFrom":"Jan 2027"}}}' | field id)
SELMA=$(call POST "$CANDIDATES" "$AT" '{"fullName":"Selma Rahal","title":"Deputy Chief Financial Officer","employerName":"Najm Industrial Group",
  "locationCity":"Dubai","locationCountry":"United Arab Emirates",
  "emails":[{"value":"selma.rahal@mail.example","kind":"personal","primary":true}],
  "phones":[{"value":"+971559876543","kind":"personal","primary":true}],
  "compensation":{"currency":"AED","baseSalary":980000,"noticePeriod":"3 months","expectations":{"mobility":"country"}}}' | field id)
TARIQ=$(call POST "$CANDIDATES" "$AT" '{"fullName":"Tariq Nasser","title":"Chief Financial Officer"}' | field id)
call PUT "$CANDIDATES/$MARGOT/background" "$AT" "{\"localNational\":\"not_local_national\",\"nationality\":\"LB\",\"gender\":\"female\",\"version\":$(call GET "$CANDIDATES/$MARGOT/background" "$AT" | field version)}" >/dev/null

say "documents and notes"
upload POST "$CANDIDATES/$MARGOT/documents" "$AT" -F "file=@$WORK/cv_margot.docx" -F category=cv >/dev/null
sql -c "insert into app_lm_person_photo (person_id, content, content_type)
        select person_id, decode('$(base64 < "$WORK/photo.png" | tr -d '\n')', 'base64'), 'image/png'
        from app_lm_project_candidate where id = '$MARGOT'" >/dev/null
upload POST "$CANDIDATES/$MARGOT/documents" "$AT" -F "file=@$WORK/reference_margot.pdf;type=application/pdf" -F category=reference >/dev/null
upload POST "$CANDIDATES/$SELMA/documents" "$AT" -F "file=@$WORK/cv_selma.docx" -F category=cv >/dev/null
upload POST "$CANDIDATES/$SELMA/documents" "$AT" -F "file=@$WORK/reference_selma.pdf;type=application/pdf" -F category=reference >/dev/null
call POST "$CANDIDATES/$MARGOT/notes" "$AT" '{"kind":"general","body":"Strong referee feedback from two banks. Prefers a group with a listed or IPO path. Wants a seat on the executive committee, not only the finance function.","allPositions":false}' >/dev/null
call POST "$CANDIDATES/$SELMA/notes" "$AT" '{"kind":"general","body":"Ready for a CFO role but wants a larger balance sheet than Najm. Current employer does not know she is looking.","allPositions":false}' >/dev/null

say "assessments"
score() { printf '{"panel":"%s","name":"%s","score":%s,"evidence":"%s"}' "$1" "$2" "$3" "$4"; }
call PUT "$CANDIDATES/$MARGOT/assessment" "$AT" "{\"scores\":[
  $(score technical "Financial strategy" 9 "Owns a consolidated plan across 14 operating companies and defended it to the board."),
  $(score technical "Capital markets" 9 "Refinanced USD 1.2 billion in 2022 and raised the group's first sukuk at Al Rostamani."),
  $(score technical "M&A integration" 8 "Three regional logistics acquisitions integrated between 2021 and 2024."),
  $(score behavioural "Board influence" 8 "The chairman gave an unprompted reference calling her the most important hire of the decade."),
  $(score behavioural "Team leadership" 7 "Built a close team that cut month-end close from 14 to 6 days; two direct reports have since been promoted."),
  $(score behavioural "Commercial judgement" 8 "Retired six under-performing investments with return-on-capital hurdles.")],
  \"report\":{
    \"careerSummary\":\"Eighteen years in Gulf finance across advisory, a family conglomerate and a diversified holding company. Margot has run treasury, capital markets and M&A and is now the senior finance voice at Harbourline.\",
    \"coreValue\":\"Combines a capital-markets background with hands-on integration experience, which is rare in candidates who have only worked in treasury. She has proven she can raise money and then run what it buys.\",
    \"concerns\":\"Has not yet held a CFO title. Has worked for a founder-led group her whole career and may find a listed board slower to decide.\",
    \"workingStyle\":\"Direct and numerate. Prefers to settle disagreements with a model on the table. Delegates well once she trusts someone, and is slow to trust.\",
    \"motivation\":\"Wants the CFO title and a seat on the executive committee. Attracted by an IPO or listing path, and by a group that will back her team's hiring.\"},
  \"markReviewed\":true}" >/dev/null
call PUT "$CANDIDATES/$SELMA/assessment" "$AT" "{\"scores\":[
  $(score technical "Financial strategy" 7 "Ran the working-capital programme and the budget cycle for five plants."),
  $(score technical "Capital markets" 6 "Strong bank relationships from corporate banking; no public issuance."),
  $(score behavioural "Team leadership" 8 "Leads a 22-person team across three countries.")],
  \"report\":{
    \"careerSummary\":\"Twelve years split between corporate banking and the finance function of an industrial group.\",
    \"coreValue\":\"Knows both sides of the bank relationship and has delivered measurable cash release.\",
    \"concerns\":null,\"workingStyle\":\"Methodical and calm under pressure.\",\"motivation\":null},
  \"markReviewed\":true}" >/dev/null

say "recorded calls"
add_call() { # add_call CANDIDATE TITLE TRANSCRIPT SUGGESTIONS(or '')
  sql -v cand="$1" -v title="$2" -v author="$ADMIN_ID" -v transcript="$3" -v suggestions="$4" <<'SQL'
WITH cand AS (
  SELECT c.person_id, c.project_id, p.workspace_id, pr.position_title
  FROM app_lm_project_candidate c
  JOIN app_lm_person p ON p.id = c.person_id
  JOIN app_lm_project pr ON pr.id = c.project_id
  WHERE c.id = :'cand'::uuid),
note AS (
  INSERT INTO app_lm_person_note (workspace_id, person_id, project_id, project_title, kind, body, author_user_id,
      occurred_at, title)
  SELECT workspace_id, person_id, project_id, position_title, 'MEETING', 'Recorded call. Transcript attached.',
      :'author'::uuid, now() - interval '3 days', :'title' FROM cand
  RETURNING id),
rec AS (
  INSERT INTO app_lm_meeting_recording (workspace_id, person_id, project_id, candidate_id, title, starts_at, ends_at,
      join_url, requested_by, status, transcript, suggestions, note_id)
  SELECT c.workspace_id, c.person_id, c.project_id, :'cand'::uuid, :'title', now() - interval '3 days',
      now() - interval '3 days' + interval '35 minutes', 'https://meet.example/' || gen_random_uuid(),
      :'author'::uuid, 'DONE', :'transcript'::jsonb, NULLIF(:'suggestions', '')::jsonb, note.id
  FROM cand c, note
  RETURNING id, note_id)
UPDATE app_lm_person_note n SET recording_id = rec.id FROM rec WHERE n.id = rec.note_id;
SQL
}
line() { printf '{"at":"%s","speaker":"%s","text":"%s","named":true}' "$1" "$2" "$3"; }
MARGOT_CALL="[
  $(line 2026-11-28T09:00:05Z "Yara Haddad" "Thanks for making the time, Margot. Tell me what would make you leave Harbourline."),
  $(line 2026-11-28T09:00:40Z "Margot Ellery" "I have built the finance function there and I am proud of it, but the CFO title belongs to the founder's nephew and that will not change. I want a seat on the executive committee and a group that is heading towards a listing."),
  $(line 2026-11-28T09:03:10Z "Yara Haddad" "And practically, what is your notice and your expectations?"),
  $(line 2026-11-28T09:03:30Z "Margot Ellery" "Three months, though Harbourline would probably let me go sooner if I handled the handover well. On pay I am at about 2.5 million all in today and I would want to be near 2.8 or above, with a meaningful long-term plan."),
  $(line 2026-11-28T09:07:00Z "Yara Haddad" "Would you relocate?"),
  $(line 2026-11-28T09:07:15Z "Margot Ellery" "Riyadh is possible for the right group. Abu Dhabi and Dubai are fine, and my family is settled in Dubai so anything else would need a real reason.")]"
add_call "$MARGOT" "Intro call with Margot Ellery" "$MARGOT_CALL" ""
SELMA_CALL="[
  $(line 2026-11-27T14:00:05Z "Yara Haddad" "Where are you based at the moment, and how long is your notice?"),
  $(line 2026-11-27T14:00:30Z "Selma Rahal" "I moved to Abu Dhabi in October, the family followed in the new year plan. My notice is only one month, it was renegotiated last spring."),
  $(line 2026-11-27T14:02:10Z "Yara Haddad" "What are you looking for next?"),
  $(line 2026-11-27T14:02:30Z "Selma Rahal" "I want to be the CFO of a larger business. I am tired of being the deputy who does all the work and watches the title go to someone else.")]"
SELMA_SUGGESTIONS="[
  {\"id\":\"11111111-1111-4111-8111-111111111111\",\"kind\":\"LOCATION\",\"value\":{\"city\":\"Abu Dhabi\",\"country\":\"United Arab Emirates\"},\"said\":\"I moved to Abu Dhabi in October, the family followed in the new year plan.\",\"at\":\"00:00:30\",\"status\":\"PENDING\",\"applied\":null},
  {\"id\":\"22222222-2222-4222-8222-222222222222\",\"kind\":\"NOTICE_PERIOD\",\"value\":{\"text\":\"1 month\"},\"said\":\"My notice is only one month, it was renegotiated last spring.\",\"at\":\"00:00:30\",\"status\":\"PENDING\",\"applied\":null},
  {\"id\":\"33333333-3333-4333-8333-333333333333\",\"kind\":\"MOTIVATION\",\"value\":{\"text\":\"Wants to be CFO of a larger business rather than the deputy who does the work.\"},\"said\":\"I want to be the CFO of a larger business. I am tired of being the deputy who does all the work and watches the title go to someone else.\",\"at\":\"00:02:30\",\"status\":\"PENDING\",\"applied\":null}]"
add_call "$SELMA" "Intro call with Selma Rahal" "$SELMA_CALL" "$SELMA_SUGGESTIONS"

say "templates"
TEMPLATE_IDS=()
TEMPLATE_LINES=()
shopt -s nullglob
if [ -n "${TEMPLATES:-}" ]; then IFS=: read -r -a FILES <<<"$TEMPLATES"; else FILES=("$ROOT"/ops/dev/report-templates/*.docx); fi
for file in "${FILES[@]+"${FILES[@]}"}"; do
  name=$(basename "$file" .docx)
  id=$(upload POST /report-templates "$AT" -F "file=@$file" -F "name=$name" | field id)
  TEMPLATE_IDS+=("$id")
  say "  $name uploaded, waiting for the AI reading"
  status=queued
  for _ in $(seq 1 90); do
    status=$(call GET "/report-templates/$id" "$AT" | field readStatus)
    case "$status" in queued|reading) sleep 2 ;; *) break ;; esac
  done
  TEMPLATE_LINES+=("  $name  →  readStatus=$status  (id $id)")
done

cat <<DONE

Report Test Firm$TAG is ready — password for both: $PASSWORD
  $ADMIN        admin, the consultant on the report (Managing Partner, +971 4 555 0100)
  $RESEARCHER   researcher seated on the position (cannot manage templates)
Position: Chief Financial Officer   http://localhost:5173/projects/$PROJECT
  Margot Ellery  — full record, photo, CV + reference, scored, report text, call. Assessment tab → Create confidential report
  Selma Rahal    — record says Dubai / 3 months, her call says Abu Dhabi / 1 month: both unsettled, pick one;
                   motivation comes from the call (nothing written in the Assessment)
  Tariq Nasser   — name and title only: Needs input, no CV
Templates (Settings → Confidential report templates):
$(printf '%s\n' "${TEMPLATE_LINES[@]:-  none — put .docx files in ops/dev/report-templates/ (gitignored) or set TEMPLATES}")
Review fields, confirm what is flagged, Publish, Make default — then create a report in each.
DONE
