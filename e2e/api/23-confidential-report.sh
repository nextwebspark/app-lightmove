#!/usr/bin/env bash
# Confidential reports (docs/confidential-reports.md): Standard's branding in Settings, and a report on one candidate
# drafted, kept, created into the person's Documents, created again as a version — and who may reach any of it.
#
# No AI: the lead switches AI-drafted assessments off (V279 founds a workspace with them on), so the draft comes from
# the record alone and no model is asked. No converter either: every file asserted here is the Word one, and the PDF with its attachments is
# ConfidentialReportIntegrationTest's.
#
# Builds its own cast: a lead (admin), a researcher seated on the mandate, a member seated nowhere, a client
# representative attached to the mandate, and the admin of another workspace.
set -uo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

section "23 — confidential reports: branding, draft, create, access"

login_as() { # login_as EMAIL -> access token
  post_json /auth/login "$(jq -nc --arg e "$1" --arg p "$PASSWORD" '{email:$e, password:$p}')" >/dev/null
  json '.accessToken'
}

signup_verified() { # signup_verified EMAIL FULLNAME -> access token, verified, no workspace yet
  post_json /auth/signup "$(jq -nc --arg e "$1" --arg p "$PASSWORD" --arg n "$2" \
    '{fullName:$n, email:$e, password:$p, termsAccepted:true}')" >/dev/null
  post_json /auth/verify "$(jq -nc --arg t "$(token_for "$1" verify)" '{token:$t}')" >/dev/null
  login_as "$1"
}

make_workspace() { # make_workspace TOKEN NAME
  post_json /onboarding/workspace "$(jq -nc --arg n "$2" '{mode:"COMPANY", name:$n}')" -H "$(auth_header "$1")" >/dev/null
}

accept_invite_signup() { # accept_invite_signup EMAIL FULLNAME
  post_json /onboarding/accept-invitation-signup \
    "$(jq -nc --arg t "$(token_for "$1" accept-invite)" --arg n "$2" --arg p "$PASSWORD" \
       '{token:$t, fullName:$n, password:$p, termsAccepted:true}')" >/dev/null
}

member_id_of() {
  sql "SELECT m.id FROM app_lm_workspace_member m JOIN app_lm_user u ON u.id = m.user_id
       WHERE u.email = '$1' AND m.status = 'ACTIVE'"
}

is_word() { [ "$(head -c 2 "$RUN_DIR/.body")" = "PK" ] && echo yes || echo no; }

await_report() { # await_report STATUS -> the status the report settled on, waiting out queued and running (in a subshell)
  local attempts=100 got
  while :; do
    get "$REPORT" -H "$LEAD"
    got=$(json '.status')
    [ "$got" = "$1" ] && break
    case "$got" in queued|running) ;; *) break ;; esac
    attempts=$((attempts - 1))
    [ "$attempts" -le 0 ] && break
    sleep 0.1
  done
  printf '%s' "$got"
}

# --- the cast -------------------------------------------------------------------

LEAD_EMAIL=$(new_email crlead)
RESEARCHER_EMAIL=$(new_email crresearcher)
MEMBER_EMAIL=$(new_email crmember)
REP_EMAIL=$(new_email crrep)
OUTSIDER_EMAIL=$(new_email croutsider)

LEAD_TOKEN=$(signup_verified "$LEAD_EMAIL" "Yara Haddad")
make_workspace "$LEAD_TOKEN" "Report Firm $(date +%s)$RANDOM"
LEAD="$(auth_header "$(login_as "$LEAD_EMAIL")")"
http PUT /workspace/ai-controls -H 'Content-Type: application/json' \
  -d '{"draftAssessments":false,"enrichAutomatically":false}' -H "$LEAD" >/dev/null

for invitee in "$RESEARCHER_EMAIL" "$MEMBER_EMAIL"; do
  post_json /invitations "$(jq -nc --arg e "$invitee" '[{email:$e, role:"MEMBER"}]')" -H "$LEAD" >/dev/null
done
accept_invite_signup "$RESEARCHER_EMAIL" "Rex Researcher"
accept_invite_signup "$MEMBER_EMAIL" "Mia Member"
RESEARCHER="$(auth_header "$(login_as "$RESEARCHER_EMAIL")")"
MEMBER="$(auth_header "$(login_as "$MEMBER_EMAIL")")"

post_json /clients '{"customName":"Group Finance"}' -H "$LEAD" >/dev/null
post_json /projects "$(jq -nc --arg c "$(json '.id')" '{clientId:$c, positionTitle:"Chief Financial Officer"}')" -H "$LEAD"
check_status 23.0 "the lead creates the mandate" 201
PROJECT=$(json '.id')

http PUT "/projects/$PROJECT/members/$(member_id_of "$RESEARCHER_EMAIL")" \
  -H 'Content-Type: application/json' -d '{"role":"RESEARCHER"}' -H "$LEAD"
check_status 23.0a "…seats a researcher on it" 200

post_json "/projects/$PROJECT/representatives/invitations" \
  "$(jq -nc --arg e "$REP_EMAIL" '{fullName:"Cora Client", position:"Group CFO", email:$e}')" -H "$LEAD" >/dev/null
accept_invite_signup "$REP_EMAIL" "Cora Client"
REP="$(auth_header "$(login_as "$REP_EMAIL")")"

OUTSIDER_TOKEN=$(signup_verified "$OUTSIDER_EMAIL" "Otis Outsider")
make_workspace "$OUTSIDER_TOKEN" "Rival Firm $(date +%s)$RANDOM"
OUTSIDER="$(auth_header "$(login_as "$OUTSIDER_EMAIL")")"

# --- Standard's branding ----------------------------------------------------------

section "23.1  Settings → Confidential report templates"

get /report-settings -H "$MEMBER"
check_status 23.1 "any staff member reads Standard's branding" 200
check 23.1a "…which starts on the default accent" "#1F2A37" "$(json '.accentColour')"

http PUT /report-settings -H 'Content-Type: application/json' -d '{"accentColour":"#0f5c63","showCreditLine":false}' \
  -H "$MEMBER"
check_status 23.2 "a member changes none of it" 403

http PUT /report-settings -H 'Content-Type: application/json' -d '{"accentColour":"#0f5c63","showCreditLine":false}' \
  -H "$LEAD"
check_status 23.3 "an admin sets the accent and switches the credit line off" 200
check 23.3a "…stored upper case" "#0F5C63" "$(json '.accentColour')"

http PUT /report-settings -H 'Content-Type: application/json' -d '{"accentColour":"teal","showCreditLine":true}' \
  -H "$LEAD"
check_code 23.3b "a colour that is not six hex digits is refused" 400 VALIDATION_FAILED

post_json "/report-settings/preview?format=docx" '{"accentColour":"#7A1F2B","showCreditLine":true}' -H "$LEAD"
check_status 23.4 "an admin previews Standard on the fictional candidate as Word" 200
check 23.4a "…and gets a Word file" yes "$(is_word)"

get /report-templates/standard/starting-point -H "$LEAD"
check_status 23.5 "an admin downloads Standard as a starting point" 200
check 23.5a "…as a Word file" yes "$(is_word)"

get /report-settings -H "$REP"
check_status 23.6 "a client representative reads none of it" 403

section "23.1b  uploaded templates"

TEMPLATE_DIR="$RUN_DIR/23-templates"
mkdir -p "$TEMPLATE_DIR"
get /report-templates/standard/starting-point -H "$LEAD"
cp "$RUN_DIR/.body" "$TEMPLATE_DIR/Our_report.docx"
printf '%%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%%%EOF\n' > "$TEMPLATE_DIR/Our_report.pdf"

http POST /report-templates -F "file=@$TEMPLATE_DIR/Our_report.pdf;type=application/pdf" -H "$LEAD"
check_code 23.7 "a PDF is refused: templates are Word files" 400 REPORT_TEMPLATE_NOT_WORD
http POST /report-templates -F "file=@$TEMPLATE_DIR/Our_report.docx" -H "$MEMBER"
check_status 23.7a "a member uploads none" 403

http POST /report-templates -F "file=@$TEMPLATE_DIR/Our_report.docx" -F "name=Our report" -H "$LEAD"
check_status 23.8 "an admin uploads Standard's starting point, changed or not, as the firm's own" 201
TEMPLATE=$(json '.id')
check 23.8a "…which carries its own tags, so it is read at once, with no AI" read "$(json '.readStatus')"
check 23.8b "…as Standard's tags" true "$(json '.standardTags')"
post_json "/report-templates/$TEMPLATE/publish" "$(jq -nc --argjson v "$(json '.version')" '{version:$v}')" -H "$LEAD"
check 23.8c "…and is published" ready "$(json '.status')"

http PUT /report-templates/default -H 'Content-Type: application/json' \
  -d "$(jq -nc --arg t "$TEMPLATE" '{templateId:$t}')" -H "$LEAD"
check_status 23.9 "it becomes the template new reports start in" 204
get /report-templates -H "$MEMBER"
check 23.9a "…which any staff member sees in the list" true "$(json ".[] | select(.id == \"$TEMPLATE\") | .isDefault")"
get /report-templates -H "$REP"
check_status 23.9b "a client representative reads none of it" 403

http DELETE "/report-templates/$TEMPLATE" -H "$LEAD"
check_status 23.9c "it is deleted" 204
get /report-templates -H "$LEAD"
check 23.9d "…and the list is empty again" 0 "$(json 'length')"

# --- a report ---------------------------------------------------------------------

section "23.2  a report drafted, kept, created and created again"

post_json "/projects/$PROJECT/candidates" '{"fullName":"Margot Ellery","title":"Group Finance Director",
  "employerName":"Harbourline Holdings","locationCity":"Dubai","locationCountry":"United Arab Emirates",
  "emails":[{"value":"m.ellery@harbourline.example","kind":"work","primary":true},
            {"value":"margot.ellery@mail.example","kind":"personal"}],
  "phones":[{"value":"+971501234567","kind":"personal"}],
  "compensation":{"currency":"AED","baseSalary":1450000,"noticePeriod":"3 months",
                  "expectations":{"mobility":"region","availableFrom":"Jan 2027"}}}' -H "$LEAD"
check_status 23.10 "the lead files a candidate" 201
CANDIDATE=$(json '.id')
REPORT="/projects/$PROJECT/candidates/$CANDIDATE/confidential-report"

get "$REPORT" -H "$LEAD"
check 23.11 "before anything is started there is no report" none "$(json '.status')"

post_json "$REPORT" '{"template":"standard"}' -H "$LEAD"
check_status 23.12 "the lead starts a draft" 202
check 23.12a "…which is queued for the worker" queued "$(json '.status')"

check 23.13 "the worker drafts it from the record" review "$(await_report review)"
get "$REPORT" -H "$LEAD"
check_contains 23.13a "…and says the AI was off" aiOff "$(json '.draft.notices | join(",")')"
CONTACT=$(json '.draft.fields[] | select(.key == "contact") | .value')
check_contains 23.13b "…with the personal email as the contact" "margot.ellery@mail.example" "$CONTACT"
case "$CONTACT" in
  *harbourline.example*) fail 23.13c "…never the employer's mailbox" "contact was [$CONTACT]" ;;
  *) pass 23.13c "…never the employer's mailbox" ;;
esac
check 23.13d "…and says when it expires unless it is changed" yes "$([ "$(json '.expiresAt')" != null ] && echo yes || echo no)"
VERSION=$(json '.version')

http PUT "$REPORT/draft" -H 'Content-Type: application/json' \
  -d "$(jq -nc --argjson v "$VERSION" '{version:$v, fields:[{key:"mobility", value:"Open to Riyadh"}]}')" -H "$LEAD"
check_status 23.14 "the lead keeps an edit" 200
check 23.14a "…which is the lead's now" you "$(json '.draft.fields[] | select(.key == "mobility") | .source')"

http PUT "$REPORT/draft" -H 'Content-Type: application/json' \
  -d "$(jq -nc --argjson v "$VERSION" '{version:$v, fields:[]}')" -H "$RESEARCHER"
check_code 23.15 "a draft read before that edit cannot be kept over it" 409 CONFIDENTIAL_REPORT_STALE

get "$REPORT" -H "$LEAD"
post_json "$REPORT/preview" "$(jq -nc --argjson v "$(json '.version')" '{version:$v, fields:[]}')" -H "$LEAD"
check_code 23.15a "with no converter here, a draft's PDF preview is not made" 503 DOCUMENT_PDF_UNAVAILABLE

get "$REPORT" -H "$LEAD"
VERSION=$(json '.version')
post_json "$REPORT/create" "$(jq -nc --argjson v "$VERSION" '{version:$v, fields:[]}')" -H "$LEAD"
check_status 23.16 "the lead creates the report" 200
check 23.16a "…and it is created" created "$(json '.status')"
DOCUMENT=$(json '.documentId')

get "/projects/$PROJECT/candidates/$CANDIDATE/documents" -H "$LEAD"
check 23.17 "it is filed in the person's Documents as a confidential report" confidential_report \
  "$(json ".[] | select(.id == \"$DOCUMENT\") | .category")"
check 23.17a "…titled for the position" "Confidential report · Chief Financial Officer" \
  "$(json ".[] | select(.id == \"$DOCUMENT\") | .title")"
VERSION_ID=$(json ".[] | select(.id == \"$DOCUMENT\") | .versions[0].id")

get "/projects/$PROJECT/candidates/$CANDIDATE/documents/$DOCUMENT/versions/$VERSION_ID/content" -H "$LEAD"
check_status 23.18 "the report downloads" 200
check 23.18a "…as a Word file" yes "$(is_word)"

get "$REPORT" -H "$LEAD"
post_json "$REPORT/create" "$(jq -nc --argjson v "$(json '.version')" '{version:$v, fields:[]}')" -H "$LEAD"
check_status 23.19 "creating it again succeeds" 200
check 23.19a "…into the same document" "$DOCUMENT" "$(json '.documentId')"
get "/projects/$PROJECT/candidates/$CANDIDATE/documents" -H "$LEAD"
check 23.19b "…as its second version" 2 "$(json ".[] | select(.id == \"$DOCUMENT\") | .versions | length")"

http DELETE "$REPORT" -H "$LEAD"
check_code 23.20 "a created report is not discarded" 409 CONFIDENTIAL_REPORT_ALREADY_CREATED

check 23.21 "creating it is in the audit trail" 2 "$(await_sql \
  "SELECT count(*) FROM app_lm_audit_event WHERE event_type = 'CONFIDENTIAL_REPORT_CREATED'
   AND metadata->>'candidateId' = '$CANDIDATE'" 2)"

post_json "$REPORT" '{}' -H "$LEAD"
check_code 23.21a "a new draft is not started over a kept draft its starter never read" 409 CONFIDENTIAL_REPORT_STALE
get "$REPORT" -H "$LEAD"
post_json "$REPORT" "$(jq -nc --argjson v "$(json '.version')" '{version:$v}')" -H "$LEAD"
check_status 23.22 "a new draft can be started over the created report" 202
check 23.22a "…and is drafted" review "$(await_report review)"
http DELETE "$REPORT" -H "$LEAD"
check_code 23.22b "…but discarding it is refused, since the report stays in Documents" 409 \
  CONFIDENTIAL_REPORT_ALREADY_CREATED

# --- attachments --------------------------------------------------------------------

section "23.2b  documents the PDF carries after the report"

ATTACH_DIR="$RUN_DIR/23-attach"
mkdir -p "$ATTACH_DIR"
printf '%%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]>>endobj\ntrailer<</Root 1 0 R>>\n%%%%EOF\n' \
  > "$ATTACH_DIR/Reference_Harbourline.pdf"
printf 'Call notes\n' > "$ATTACH_DIR/Call_notes.txt"
DOCS="/projects/$PROJECT/candidates/$CANDIDATE/documents"

http POST "$DOCS" -F "file=@$ATTACH_DIR/Reference_Harbourline.pdf;type=application/pdf" -F category=reference -H "$LEAD"
check_status 23.23 "the lead files a reference letter as a PDF" 201
REFERENCE_DOC=$(json '.document.id')
http POST "$DOCS" -F "file=@$ATTACH_DIR/Call_notes.txt;type=text/plain" -F category=other -H "$LEAD"
NOTES_DOC=$(json '.document.id')

get "$REPORT" -H "$LEAD"
http PUT "$REPORT/draft" -H 'Content-Type: application/json' \
  -d "$(jq -nc --argjson v "$(json '.version')" --arg r "$REFERENCE_DOC" --arg n "$NOTES_DOC" --arg d "$DOCUMENT" \
       '{version:$v, fields:[], attachments:[$r, $n, $d]}')" -H "$LEAD"
check_status 23.24 "the lead ticks the reference, a text note and the report itself" 200
check 23.24a "…and only the reference stays: a text file and another report never go into a PDF" "$REFERENCE_DOC" \
  "$(json '.draft.attachments | join(",")')"

post_json "$REPORT/create" "$(jq -nc --argjson v "$(json '.version')" '{version:$v, fields:[]}')" -H "$LEAD"
check_status 23.25 "the report is created with it" 200
check 23.25a "…pinning the reference's version under its file name" "Reference_Harbourline.pdf:true" \
  "$(json '.attachments[] | "\(.fileName):\(.onFile)"')"

get "$REPORT/pdf" -H "$LEAD"
check_code 23.26 "with no converter here, the report's PDF is not offered" 400 DOCUMENT_PDF_FORMAT_UNSUPPORTED
get "$REPORT/pdf" -H "$REP"
check_status 23.26a "…and a client representative reaches none of it" 403

http DELETE "$DOCS/$REFERENCE_DOC" -H "$LEAD"
check_status 23.27 "the reference is deleted from Documents" 204
get "$REPORT" -H "$LEAD"
check 23.27a "…and the report says its PDF now leaves it out" false "$(json '.attachments[0].onFile')"

# --- who reaches it -----------------------------------------------------------------

section "23.3  who reaches a report"

get "$REPORT" -H "$RESEARCHER"
check_status 23.30 "the researcher seated on the mandate reads it" 200

get "$REPORT" -H "$MEMBER"
check_code 23.31 "a member seated nowhere on the mandate does not" 403 FORBIDDEN

get "$REPORT" -H "$REP"
check_status 23.32 "the client representative reads none of it" 403
post_json "$REPORT" '{}' -H "$REP"
check_status 23.32a "…and starts none" 403
post_json "$REPORT/preview" '{"version":0,"fields":[]}' -H "$REP"
check_status 23.32b "…nor previews one" 403

get "$REPORT" -H "$OUTSIDER"
check_code 23.33 "another workspace's admin finds nothing — the mandate does not exist for them" 404 NOT_FOUND

summary
