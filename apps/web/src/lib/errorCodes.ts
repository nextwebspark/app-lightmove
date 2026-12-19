import { ApiRequestError } from "./apiClient";
import { AutosaveFailedError } from "./useAutosave";
import { defineWording, type WordingEntrySpec } from "./wording/wording";

/** The terms tick's words when left unticked, on every door that asks (#928). */
export const TERMS_REQUIRED_MESSAGE = "Tick the box to accept the Terms and Privacy Policy.";
export const DPA_REQUIRED_MESSAGE = "Tick the box to accept the Data Processing Agreement.";

/**
 * The backend's ErrorCode enum, mirrored — the machine-readable identity every failure carries.
 * UI switches on these; `messageFor` is the one place user-facing wording lives, so the same failure
 * never reads differently on two screens.
 */
export type ApiErrorCode =
  | "VALIDATION_FAILED"
  | "INVALID_CREDENTIALS"
  | "SSO_NOT_CONFIGURED"
  | "ACCOUNT_LOCKED"
  | "ACCOUNT_SUSPENDED"
  | "EMAIL_NOT_VERIFIED"
  | "EMAIL_ALREADY_REGISTERED"
  | "EMAIL_UNDELIVERABLE"
  | "EMAIL_DISPOSABLE"
  | "EMAIL_NOT_WORK_ADDRESS"
  | "TOKEN_INVALID"
  | "TOKEN_EXPIRED"
  | "REGISTRATION_EXPIRED"
  | "TERMS_VERSION_OUTDATED"
  | "DPA_ACCEPTANCE_REQUIRED"
  | "DPA_VERSION_OUTDATED"
  | "REFRESH_TOKEN_INVALID"
  | "REFRESH_TOKEN_REUSED"
  | "CURRENT_PASSWORD_INVALID"
  | "PASSWORD_NOT_SET"
  | "MFA_CODE_INVALID"
  | "MFA_ALREADY_ENABLED"
  | "MFA_NOT_ENABLED"
  | "MFA_SETUP_NOT_STARTED"
  | "MFA_UNAVAILABLE"
  | "MFA_SIGN_IN_AGAIN"
  | "PLATFORM_TWO_FACTOR_REQUIRED"
  | "PLATFORM_STEP_UP_REQUIRED"
  | "PROMPT_CONTRACT_BROKEN"
  | "PROMPT_MODEL_UNAVAILABLE"
  | "PROMPT_TRIAL_UNAVAILABLE"
  | "PROMPT_ALREADY_LIVE"
  | "EVAL_SUBJECT_UNAVAILABLE"
  | "EVAL_IMPORT_INVALID"
  | "EVAL_RUN_IN_PROGRESS"
  | "EVAL_RUN_TOO_LARGE"
  | "EVAL_NO_CASES"
  | "EVAL_CALIBRATION_NO_PAIRS"
  | "EVAL_CALIBRATION_INCOMPLETE"
  | "EVAL_JUDGE_CHECK_IN_PROGRESS"
  | "PLATFORM_SETTING_NOT_CHANGED"
  | "WORDING_PLACEHOLDERS_CHANGED"
  | "WORDING_FORBIDDEN_WORD"
  | "WORDING_NOTHING_TO_PUBLISH"
  | "WORDING_DRAFT_OUTDATED"
  | "WORDING_DRAFTS_CHANGE_NOTHING"
  | "WORDING_ALREADY_LIVE"
  | "WORDING_RELEASE_BREAKS_RULES"
  | "SUBPROCESSOR_NOTICE_CLOSED"
  | "MIGRATION_FIRM_NOT_ELIGIBLE"
  | "MIGRATION_UPLOAD_NOT_OPEN"
  | "MIGRATION_BUNDLE_TOO_LARGE"
  | "MIGRATION_PART_INVALID"
  | "MIGRATION_UPLOAD_INCOMPLETE"
  | "MIGRATION_CHECK_RUNNING"
  | "ACCOUNT_SIGN_IN_AGAIN"
  | "ACCOUNT_HANDOVER_REQUIRED"
  | "SESSION_NOT_FOUND"
  | "CURRENT_SESSION_NOT_REVOCABLE"
  | "WORKSPACE_NOT_FOUND"
  | "ALREADY_IN_WORKSPACE"
  | "NOT_A_MEMBER"
  | "FORBIDDEN"
  | "INVITATION_INVALID"
  | "INVITATION_EXPIRED"
  | "INVITATION_EMAIL_NOT_SENT"
  | "LAST_ADMIN"
  | "MEMBER_LEADS_PROJECTS"
  | "CLIENT_ALREADY_EXISTS"
  | "PROJECT_LAST_LEAD"
  | "BULK_ADD_SCOPE_TOO_LARGE"
  | "TRIAGE_BULK_SCOPE_TOO_LARGE"
  | "TRIAGE_COMPANY_ALREADY_HELD"
  | "TRIAGE_COMPANY_NOT_EDITABLE"
  | "TRIAGE_COMPANY_HAS_EXECUTIVES"
  | "CANDIDATE_ALREADY_MAPPED"
  | "CANDIDATE_POSSIBLE_DUPLICATE"
  | "CANDIDATE_KEYS_NAME_ANOTHER"
  | "PERSON_PROFILE_HELD"
  | "PERSON_NOTE_NOT_YOURS"
  | "COMPANY_NOTE_NOT_YOURS"
  | "PERSON_DOCUMENT_DUPLICATE"
  | "PERSON_DOCUMENT_NOT_YOURS"
  | "PERSON_DOCUMENT_LIMIT"
  | "DOCUMENT_PDF_UNAVAILABLE"
  | "DOCUMENT_PDF_NOT_CONVERTIBLE"
  | "DOCUMENT_PDF_FORMAT_UNSUPPORTED"
  | "REPORT_LOGO_UNREADABLE"
  | "REPORT_LOGO_TOO_LARGE"
  | "REPORT_TEMPLATE_NOT_WORD"
  | "REPORT_TEMPLATE_TOO_LARGE"
  | "REPORT_TEMPLATE_HAS_MACROS"
  | "REPORT_TEMPLATE_UNREADABLE"
  | "REPORT_TEMPLATE_TAGS_UNKNOWN"
  | "REPORT_TEMPLATE_TAGS_BROKEN"
  | "REPORT_TEMPLATE_NOT_READY"
  | "REPORT_TEMPLATE_BEING_READ"
  | "REPORT_TEMPLATE_TAGGED_BY_HAND"
  | "REPORT_TEMPLATE_NOT_PUBLISHED"
  | "REPORT_TEMPLATE_LIMIT"
  | "REPORT_TEMPLATE_STALE"
  | "CONFIDENTIAL_REPORT_IN_PROGRESS"
  | "CONFIDENTIAL_REPORT_TEMPLATE_UNAVAILABLE"
  | "CONFIDENTIAL_REPORT_TEMPLATE_GONE"
  | "CONFIDENTIAL_REPORT_TEMPLATE_BROKEN"
  | "CONFIDENTIAL_REPORT_TEMPLATE_CHANGED"
  | "CONFIDENTIAL_REPORT_NOT_READY"
  | "CONFIDENTIAL_REPORT_NOT_SETTLED"
  | "CONFIDENTIAL_REPORT_STALE"
  | "CONFIDENTIAL_REPORT_ALREADY_CREATED"
  | "CONFIDENTIAL_REPORT_ATTACHMENT_PROTECTED"
  | "CONFIDENTIAL_REPORT_ATTACHMENT_TOO_LONG"
  | "CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE"
  | "CONFIDENTIAL_REPORT_PDF_TOO_LARGE"
  | "EMAIL_IMAGE_UNREADABLE"
  | "EMAIL_IMAGE_TOO_LARGE"
  | "EMAIL_SIGNATURE_NOT_FOUND"
  | "EMAIL_SIGNATURE_LIMIT_REACHED"
  | "EMAIL_TEMPLATE_NOT_FOUND"
  | "EMAIL_TEMPLATE_NOT_YOURS"
  | "EMAIL_TEMPLATE_LIMIT_REACHED"
  | "EMAIL_TEMPLATE_STALE"
  | "OUTREACH_TOKENS_UNFILLED"
  | "CANDIDATE_TAG_EXISTS"
  | "CANDIDATE_TAG_RETIRED"
  | "CANDIDATE_ASSESSMENT_STALE"
  | "PERSON_BACKGROUND_STALE"
  | "CANDIDATE_ASSESSMENT_NO_CRITERIA"
  | "CANDIDATE_ASSESSMENT_NOTHING_OPEN"
  | "CANDIDATE_ASSESSMENT_NOTHING_NEW"
  | "ASSESSMENT_UNCONFIRMED_SCORES"
  | "ASSESSMENT_DRAFT_ALREADY_DECIDED"
  | "AI_ASSESSMENT_DISABLED"
  | "RANKING_SCENARIO_STALE"
  | "DASHBOARD_NOT_FOUND"
  | "DASHBOARD_READ_ONLY"
  | "DASHBOARD_STALE"
  | "DASHBOARD_TOO_MANY_WIDGETS"
  | "START_PAGE_UNAVAILABLE"
  | "CHART_QUERY_NOT_FOUND"
  | "CHART_TYPE_NOT_ALLOWED"
  | "CHART_OPTION_INVALID"
  | "CHART_UNAVAILABLE"
  | "RANKING_BRIEF_CHANGED"
  | "AI_UNAVAILABLE"
  | "PIPELINE_STAGE_NOT_EMPTY"
  | "PIPELINE_STAGE_REQUIRED"
  | "PIPELINE_DEFAULT_IN_PROCESS"
  | "PIPELINE_STATUS_HELD"
  | "PIPELINE_STATUS_REQUIRED"
  | "PIPELINE_LABEL_TAKEN"
  | "PIPELINE_STATUS_RETIRED"
  | "PIPELINE_ORDER_INVALID"
  | "EXIT_REASON_TAKEN"
  | "EXIT_REASON_RETIRED"
  | "EXIT_REASON_REQUIRED"
  | "EXIT_REASON_NOTE_REQUIRED"
  | "EXIT_REASON_NOT_OFFERED"
  | "PERSON_OWNER_NOT_STAFF"
  | "PERSON_DO_NOT_CONTACT"
  | "PERSON_OBJECTION_HELD"
  | "PERSON_SUPPRESSED"
  | "PERSON_PROCESSING_RESTRICTED"
  | "PERSON_PROCESSING_RESTRICTION_NOT_YOURS"
  | "PERSON_RESEARCH_NEEDS_PROFILE"
  | "PERSON_RESEARCH_REFRESHING"
  | "PERSON_ERASE_SEND_IN_FLIGHT"
  | "SUPPRESSION_UNAVAILABLE"
  | "CANDIDATE_PRIVACY_NOT_SET_UP"
  | "CONSENT_EVIDENCE_IN_USE"
  | "CONSENT_PROOF_LOCKED"
  | "PRIVACY_NOTICE_NO_EMAIL"
  | "PRIVACY_NOTICE_RECENTLY_SENT"
  | "PRIVACY_NOTICE_DAILY_LIMIT"
  | "PRIVACY_LINK_EXPIRED"
  | "CONSENT_REQUESTS_OFF"
  | "CONSENT_ALREADY_GIVEN"
  | "CONSENT_RECENTLY_REQUESTED"
  | "SHARE_CLIENT_CONFIDENTIAL"
  | "TASK_ASSIGNEE_NOT_ON_TEAM"
  | "TASK_NOT_YOURS"
  | "TASK_CLOSED"
  | "STRATEGY_SEARCH_NAME_TAKEN"
  | "ASSISTANT_UNAVAILABLE"
  | "ASSISTANT_BUSY"
  | "ASSISTANT_STILL_ANSWERING"
  | "ASSISTANT_PROPOSAL_ALREADY_ACCEPTED"
  | "FILE_TOO_LARGE"
  | "REQUEST_TOO_LARGE"
  | "UNSUPPORTED_FILE_TYPE"
  | "IMPORT_FILE_UNREADABLE"
  | "IMPORT_TOO_MANY_ROWS"
  | "IMPORT_ENRICHMENT_TOO_LARGE"
  | "CUSTOM_COLUMN_NAME_TAKEN"
  | "CUSTOM_COLUMN_LIMIT_REACHED"
  | "POSITION_DOCUMENT_UNREADABLE"
  | "CONTACT_LOOKUP_UNAVAILABLE"
  | "CONTACT_LOOKUP_TURNED_OFF"
  | "CONTACT_LOOKUP_NO_CREDITS"
  | "CONTACT_LOOKUP_FAILED"
  | "CONTACT_LOOKUP_NO_PROFILE"
  | "PROFILE_LOOKUP_NOT_A_PROFILE"
  | "PROFILE_LOOKUP_FAILED"
  | "CONTACT_LIMIT_REACHED"
  | "INSUFFICIENT_CREDITS"
  | "FAIR_USE_REACHED"
  | "TRIAL_ENDED"
  | "BILLING_UNAVAILABLE"
  | "BILLING_PLAN_UNKNOWN"
  | "BILLING_PACK_UNKNOWN"
  | "SUBSCRIPTION_BILLED_BY_STRIPE"
  | "SEAT_LIMIT_REACHED"
  | "EXECUTIVE_SOURCING_UNAVAILABLE"
  | "EXECUTIVE_SOURCING_TOO_MANY_COMPANIES"
  | "EXECUTIVE_SOURCING_IN_PROGRESS"
  | "PEOPLE_SEARCH_UNAVAILABLE"
  | "PEOPLE_SEARCH_NO_CREDITS"
  | "PEOPLE_SEARCH_FAILED"
  | "PEOPLE_SEARCH_REJECTED"
  | "PEOPLE_SEARCH_EMPTY_FILTER"
  | "PEOPLE_SEARCH_PERSON_UNKNOWN"
  | "MAILBOX_UNAVAILABLE"
  | "ZOOM_UNAVAILABLE"
  | "ZOOM_NOT_CONNECTED"
  | "ZOOM_RECONNECT_NEEDED"
  | "ZOOM_CONNECT_CANCELLED"
  | "ZOOM_CONNECT_FAILED"
  | "INTEGRATION_ENCRYPTION_UNAVAILABLE"
  | "INTEGRATION_SHARED_APP_UNAVAILABLE"
  | "INTEGRATION_KEYS_REFUSED"
  | "INTEGRATION_PROVIDER_UNREACHABLE"
  | "MAILBOX_PROVIDER_UNSUPPORTED"
  | "MAILBOX_NOT_CONNECTED"
  | "MAILBOX_RECONNECT_NEEDED"
  | "MAILBOX_CONNECT_EXPIRED"
  | "MAILBOX_CONNECT_CANCELLED"
  | "MAILBOX_CONNECT_FAILED"
  | "MAILBOX_READ_NOT_GRANTED"
  | "MAILBOX_SEND_FAILED"
  | "OUTREACH_SEQUENCE_IN_USE"
  | "OUTREACH_SEQUENCE_STEPS_FIXED"
  | "OUTREACH_PERSON_SKIPPED"
  | "OUTREACH_ALREADY_ENROLLED"
  | "OUTREACH_ADDRESS_NOT_ON_FILE"
  | "OUTREACH_NOT_RUNNING"
  | "OUTREACH_BOOKING_LINK_UNAVAILABLE"
  | "OUTREACH_DAILY_CAP_REACHED"
  | "OUTREACH_DO_NOT_CONTACT"
  | "OUTREACH_THREAD_UNAVAILABLE"
  | "OUTREACH_MESSAGE_NOT_SCHEDULED"
  | "OUTREACH_MESSAGE_NOT_YOURS"
  | "OUTREACH_TOO_MANY_ATTACHMENTS"
  | "OUTREACH_ATTACHMENTS_TOO_LARGE"
  | "OUTREACH_BOOKING_LINK_FAILED"
  | "MEETING_DO_NOT_CONTACT"
  | "MEETING_SLOT_TAKEN"
  | "MEETING_SLOT_INVALID"
  | "MEETING_BOOK_FAILED"
  | "MEETING_BOOK_UNCONFIRMED"
  | "MEETING_CALENDAR_UNAVAILABLE"
  | "MEETING_NOT_EDITABLE"
  | "MEETING_NOT_YOURS"
  | "MEETING_UPDATE_FAILED"
  | "MEETING_GONE"
  | "NOTETAKER_NOT_OFFERED"
  | "NOTETAKER_NO_JOIN_LINK"
  | "NOTETAKER_NOT_YOUR_CALL"
  | "NOTETAKER_MEETING_OVER"
  | "NOTETAKER_ALREADY_SCHEDULED"
  | "NOTETAKER_NOT_CHANGEABLE"
  | "NOTETAKER_SEND_FAILED"
  | "NOTETAKER_BUSY"
  | "NOTETAKER_LINK_IN_USE"
  | "NOTETAKER_NOT_RECORDING"
  | "NOTETAKER_END_FAILED"
  | "NOTETAKER_TRANSCRIPT_GONE"
  | "NOTETAKER_NOT_READY"
  | "NOTETAKER_SUGGESTIONS_RUNNING"
  | "NOTETAKER_SUGGESTION_DECIDED"
  | "NOTETAKER_SUGGESTION_UNAVAILABLE"
  | "NOTETAKER_COPILOT_LOCKED"
  | "NOTETAKER_COPILOT_OFF"
  | "NOTETAKER_COPILOT_NOT_YOURS"
  | "NOTETAKER_COPILOT_SWITCH_NOT_YOURS"
  | "NOTETAKER_RECORDING_NOT_YOURS"
  | "NOTETAKER_RECORDING_GONE"
  | "NOTETAKER_RECORDING_UNAVAILABLE"
  | "INTERVIEW_PLAN_DRAFTING"
  | "WORKSPACE_NAME_MISMATCH"
  | "WORKSPACE_EXPORT_RUNNING"
  | "WORKSPACE_EXPORT_UNAVAILABLE"
  | "ARCHIVE_NAME_MISMATCH"
  | "CLIENT_HAS_LIVE_POSITIONS"
  | "CLIENT_ARCHIVED"
  | "CLIENT_NAME_ARCHIVED"
  | "CLIENT_COMPANY_ARCHIVED"
  | "PROJECT_ARCHIVED"
  | "TEMPLATE_STALE"
  | "TEMPLATE_FALLBACK_REQUIRED"
  | "TEMPLATE_FILE_UNREADABLE"
  | "TEMPLATE_IMPORT_INVALID"
  | "CONFLICT"
  | "RATE_LIMITED"
  | "CSRF_TOKEN_INVALID"
  | "NOT_FOUND"
  | "METHOD_NOT_ALLOWED"
  | "UNSUPPORTED_MEDIA_TYPE"
  | "NOT_ACCEPTABLE"
  | "API_KEY_NOT_FOUND"
  | "API_KEY_LIMIT_REACHED"
  | "API_KEY_READS_NOTHING"
  | "ASSISTANT_CHANGES_ALREADY_CONFIRMED"
  | "ASSISTANT_DISABLED"
  | "WEBHOOK_ENDPOINT_LIMIT_REACHED"
  | "WEBHOOK_SIGNING_UNAVAILABLE"
  | "OAUTH_GRANT_NOT_FOUND"
  | "INTERNAL_ERROR"
  | "TASK_PRESET_EXISTS";

const MESSAGES: Partial<Record<ApiErrorCode, string>> = {
  ASSISTANT_UNAVAILABLE: "The assistant could not answer just now. Try again in a moment.",
  ASSISTANT_BUSY: "The assistant is busy answering other questions. Try again in a moment.",
  ASSISTANT_STILL_ANSWERING:
    "This is taking longer than usual. The answer will appear here when it is ready — no need to ask again.",
  ASSISTANT_PROPOSAL_ALREADY_ACCEPTED: "These companies have already been filed.",
  TEMPLATE_STALE: "Someone saved this template after you opened it. Reload to see their version.",
  TEMPLATE_FALLBACK_REQUIRED:
    "The fallback template can't be archived or hidden — a title nothing else matches is drafted from it.",
  TEMPLATE_IMPORT_INVALID: "Some templates in the file are invalid, so none were imported.",
  LAST_ADMIN: "A workspace must keep at least one admin.",
  INVITATION_EMAIL_NOT_SENT: "The invitation is saved, but its email didn't go out. Try resending it in a few minutes.",
  MEMBER_LEADS_PROJECTS: "They are the only lead on active positions — hand those over first.",
  CLIENT_ALREADY_EXISTS: "That name is already taken.",
  PROJECT_LAST_LEAD: "A position must keep at least one lead.",
  WORKSPACE_NAME_MISMATCH: "Type the workspace name exactly to confirm.",
  WORKSPACE_EXPORT_RUNNING: "An export is already being built. It will be ready soon.",
  WORKSPACE_EXPORT_UNAVAILABLE: "This export is no longer available. Start a new one.",
  ARCHIVE_NAME_MISMATCH: "Type the name exactly as shown to confirm.",
  PROJECT_ARCHIVED: "This position is archived. Restore it to start outreach.",
  CLIENT_HAS_LIVE_POSITIONS: "Some of its positions are still open. Their leads archive them first.",
  CLIENT_ARCHIVED: "That one is archived. Restore it before opening a position under it.",
  CLIENT_NAME_ARCHIVED: "An archived record already has that name. Restore it instead.",
  CLIENT_COMPANY_ARCHIVED: "An archived record is already that company. Restore it instead.",
  FORBIDDEN: "You don't have permission to do this.",
  API_KEY_NOT_FOUND: "That key no longer exists. Reload to see the current list.",
  API_KEY_LIMIT_REACHED: "You have the most API keys allowed. Revoke one you no longer use.",
  ASSISTANT_CHANGES_ALREADY_CONFIRMED: "These changes were already confirmed, from here or another tab.",
  ASSISTANT_DISABLED: "The assistant is turned off for now. Contact Uncava support to turn it back on.",
  WEBHOOK_ENDPOINT_LIMIT_REACHED: "This workspace already has as many webhook endpoints as it may. Delete one first.",
  WEBHOOK_SIGNING_UNAVAILABLE: "Webhooks can't be signed here yet, so none can be added. Ask Uncava support.",
  API_KEY_READS_NOTHING: "Choose what the key may read as well as MCP access.",
  RATE_LIMITED: "Too many requests in a short time. Wait a minute and try again.",
  INVALID_CREDENTIALS: "Invalid email or password. Please try again.",
  SSO_NOT_CONFIGURED:
    "We couldn't find an SSO account for that email. Sign in with your email and password, or sign up.",
  ALREADY_IN_WORKSPACE: "You already belong to a workspace. Found another from Settings → Workspaces.",
  REGISTRATION_EXPIRED: "This sign-up has expired. Sign in again to start over.",
  TERMS_VERSION_OUTDATED: "Our terms changed again while this was open. Reload the page to read them.",
  DPA_ACCEPTANCE_REQUIRED: DPA_REQUIRED_MESSAGE,
  DPA_VERSION_OUTDATED: "The Data Processing Agreement has changed. Reload the page to read the current version.",
  EMAIL_NOT_VERIFIED: "Verify your email address to continue.",
  ACCOUNT_SUSPENDED: "This account has been suspended.",
  EMAIL_NOT_WORK_ADDRESS: "Use your work email — the domain identifies your organization.",
  CURRENT_PASSWORD_INVALID: "That is not your current password.",
  PASSWORD_NOT_SET: "This account signs in with a provider — set a password from the reset link.",
  MFA_CODE_INVALID:
    "That code didn't work. Check your authenticator app and try again, or sign in again. Too many wrong codes pause sign-in for a while.",
  MFA_ALREADY_ENABLED: "Two-factor authentication is already on.",
  MFA_NOT_ENABLED: "Two-factor authentication is already off.",
  MFA_SETUP_NOT_STARTED: "That setup has ended. Start again to get a new QR code.",
  MFA_UNAVAILABLE: "Two-factor authentication is not available yet.",
  MFA_SIGN_IN_AGAIN: "Sign out and back in, then turn on two-factor authentication within 10 minutes.",
  PLATFORM_TWO_FACTOR_REQUIRED: "Set up two-factor authentication to use the platform console.",
  PLATFORM_STEP_UP_REQUIRED: "Enter a code from your authenticator app to continue.",
  PROMPT_CONTRACT_BROKEN: "This prompt must keep its variables exactly as written.",
  PROMPT_MODEL_UNAVAILABLE: "That model can't be used for this prompt. Choose another.",
  PROMPT_TRIAL_UNAVAILABLE: "This prompt can't be tried here yet.",
  PROMPT_ALREADY_LIVE: "That version is already live.",
  EVAL_SUBJECT_UNAVAILABLE: "Cases can't be added for this prompt yet.",
  EVAL_IMPORT_INVALID: "Some rows cannot be imported. Fix the file and choose it again.",
  EVAL_RUN_IN_PROGRESS: "Another run is going. Wait for it to end, or cancel it.",
  EVAL_RUN_TOO_LARGE: "That run would make more calls than one run may.",
  EVAL_NO_CASES: "That dataset has no cases in that split.",
  EVAL_CALIBRATION_NO_PAIRS: "Finish a run on this dataset's dev cases first.",
  EVAL_CALIBRATION_INCOMPLETE: "Label every pair before checking the judge.",
  EVAL_JUDGE_CHECK_IN_PROGRESS: "The judge is being checked already.",
  PLATFORM_SETTING_NOT_CHANGED: "That value is already on its default.",
  WORDING_PLACEHOLDERS_CHANGED: "Keep the words in braces exactly as written.",
  WORDING_FORBIDDEN_WORD: "That word can't appear on screen. Say it in the product's own words.",
  WORDING_NOTHING_TO_PUBLISH: "There are no drafts to publish.",
  WORDING_DRAFT_OUTDATED:
    "Some drafts were written against wording that has since changed. Open them, check them and save them again.",
  WORDING_DRAFTS_CHANGE_NOTHING: "These drafts already say what serves now. Discard them, or change one first.",
  WORDING_ALREADY_LIVE: "That release is already live.",
  WORDING_RELEASE_BREAKS_RULES:
    "That release has wording the rules no longer allow. Publish a release that fixes it instead of putting it live.",
  SUBPROCESSOR_NOTICE_CLOSED: "This change has already taken effect, so it can no longer be objected to.",
  MIGRATION_FIRM_NOT_ELIGIBLE: "That workspace cannot take a migration.",
  MIGRATION_UPLOAD_NOT_OPEN: "This upload is no longer open. Choose the file again.",
  MIGRATION_BUNDLE_TOO_LARGE: "That file is larger than a migration takes.",
  MIGRATION_PART_INVALID: "Part of the file did not arrive whole. Choose the file again.",
  MIGRATION_UPLOAD_INCOMPLETE: "Some of the file has not arrived. Choose the file again.",
  MIGRATION_CHECK_RUNNING: "The file is being checked. Upload another once the check is done.",
  ACCOUNT_SIGN_IN_AGAIN: "Sign in again to show it's you, then delete your account within 10 minutes.",
  ACCOUNT_HANDOVER_REQUIRED: "Hand over the workspaces and positions only you run first.",
  SESSION_NOT_FOUND: "That session has already ended.",
  CURRENT_SESSION_NOT_REVOCABLE: "Use sign out to end the session you are using.",
  STRATEGY_SEARCH_NAME_TAKEN: "A search with that name is already saved here.",
  CANDIDATE_ALREADY_MAPPED: "Someone with that name is already mapped here.",
  CANDIDATE_POSSIBLE_DUPLICATE: "Your team already has someone with that name at that employer.",
  CANDIDATE_KEYS_NAME_ANOTHER: "The LinkedIn profile or email typed belongs to someone else in your candidates.",
  PERSON_PROFILE_HELD: "Another candidate in this workspace already has that LinkedIn profile.",
  PERSON_NOTE_NOT_YOURS: "Only the person who wrote this note, or an admin, can change it.",
  COMPANY_NOTE_NOT_YOURS: "Only the person who wrote this note, or an admin, can change it.",
  PERSON_DOCUMENT_DUPLICATE: "That file is already on this candidate.",
  PERSON_DOCUMENT_NOT_YOURS: "Only the person who uploaded this, or an admin, can remove it.",
  PERSON_DOCUMENT_LIMIT: "This candidate has reached the limit for documents.",
  DOCUMENT_PDF_UNAVAILABLE: "The PDF couldn't be made just now. Try again in a moment, or download the original.",
  DOCUMENT_PDF_NOT_CONVERTIBLE:
    "This file couldn't be turned into a PDF. It may be password-protected or damaged. Download the original instead.",
  DOCUMENT_PDF_FORMAT_UNSUPPORTED: "Only Word, ODT and RTF documents can be downloaded as a PDF.",
  REPORT_LOGO_UNREADABLE: "That logo couldn't be read. Upload a PNG or JPEG.",
  REPORT_LOGO_TOO_LARGE: "That logo is over 2 MB. Save a smaller copy and upload it again.",
  REPORT_TEMPLATE_NOT_WORD:
    "A PDF can't be filled in. Open the template in Word and save it as a Word Document (.docx), or ask whoever made it for the Word file.",
  REPORT_TEMPLATE_TOO_LARGE:
    "That template is over 10 MB. Most of its size is its pictures: in Word, compress them (File › Compress Pictures) and upload the file again.",
  REPORT_TEMPLATE_HAS_MACROS:
    "Uncava doesn't take Word files with macros. In Word, save a copy as a Word Document (.docx) and upload that.",
  REPORT_TEMPLATE_UNREADABLE: "That Word file couldn't be opened. Save it again in Word and upload the copy.",
  REPORT_TEMPLATE_TAGS_UNKNOWN:
    "Some of the template's tags aren't ones Uncava fills. Fix them in Word and upload it again.",
  REPORT_TEMPLATE_TAGS_BROKEN:
    "The template's tags don't pair up. Check each {{#…}} has its {{/…}}, then upload it again.",
  REPORT_TEMPLATE_NOT_READY: "This template isn't ready yet. Confirm what's flagged, or read it again.",
  REPORT_TEMPLATE_BEING_READ: "This template is still being read. Try again when it's done.",
  REPORT_TEMPLATE_TAGGED_BY_HAND:
    "This template carries its own tags. Change them in Word and replace the file.",
  REPORT_TEMPLATE_NOT_PUBLISHED: "Publish this template before making it the default.",
  REPORT_TEMPLATE_LIMIT: "Your workspace has reached the limit for report templates. Delete one to upload another.",
  REPORT_TEMPLATE_STALE: "This template changed since you opened it. Reload it to see the latest.",
  CONFIDENTIAL_REPORT_IN_PROGRESS: "A draft of this report is still being made. It will be ready in a moment.",
  CONFIDENTIAL_REPORT_TEMPLATE_UNAVAILABLE: "That template isn't published yet. Pick another, or Standard.",
  CONFIDENTIAL_REPORT_TEMPLATE_GONE:
    "The template this draft was written for has been deleted. Start a new draft in another template.",
  CONFIDENTIAL_REPORT_TEMPLATE_BROKEN:
    "This template no longer draws a report: its file needs replacing. Use another template meanwhile.",
  CONFIDENTIAL_REPORT_TEMPLATE_CHANGED:
    "The template changed since this draft was written. Its parts are updated: check them and create again.",
  CONFIDENTIAL_REPORT_NOT_READY: "This report's draft isn't here: it expired, or a new one is being made.",
  CONFIDENTIAL_REPORT_NOT_SETTLED:
    "Pick a value wherever the sources disagree, and give the candidate a name, before creating the report.",
  CONFIDENTIAL_REPORT_STALE: "This draft changed since you opened it. Reload it to see the latest.",
  CONFIDENTIAL_REPORT_ALREADY_CREATED: "This report has been created and is in Documents.",
  CONFIDENTIAL_REPORT_ATTACHMENT_PROTECTED:
    "An attached PDF is password-protected, so it can't be added to the report's PDF. Untick it, or upload a copy without the password.",
  CONFIDENTIAL_REPORT_ATTACHMENT_TOO_LONG:
    "An attached document runs over 60 pages, more than the report's PDF can carry. Untick it, or upload a shorter copy.",
  CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE:
    "An attached document couldn't be read, so it can't be added to the report's PDF. Untick it, or upload it again.",
  CONFIDENTIAL_REPORT_PDF_TOO_LARGE:
    "With these attachments the report's PDF would be too large. Untick some and try again.",
  EMAIL_IMAGE_UNREADABLE: "That picture could not be read. Use a JPEG or PNG.",
  EMAIL_IMAGE_TOO_LARGE: "That picture is too large. Use one under 5 MB.",
  EMAIL_SIGNATURE_NOT_FOUND: "That signature no longer exists. Pick another, or send without one.",
  EMAIL_SIGNATURE_LIMIT_REACHED: "You can keep up to 10 signatures. Delete one to make another.",
  EMAIL_TEMPLATE_NOT_FOUND: "That template no longer exists, or is no longer shared with you.",
  EMAIL_TEMPLATE_NOT_YOURS: "Only its owner or an admin can change this template. Duplicate it to make your own.",
  EMAIL_TEMPLATE_LIMIT_REACHED: "You can keep up to 100 email templates. Delete one to make another.",
  EMAIL_TEMPLATE_STALE: "Someone changed this template after you opened it. Reload to see their version.",
  OUTREACH_TOKENS_UNFILLED:
    "Some variables have nothing to fill them for this executive. Fill them in, give them a fallback or remove them.",
  TASK_ASSIGNEE_NOT_ON_TEAM: "They aren't on this position's team. Add them in Team & access, or pick someone who is.",
  TASK_NOT_YOURS: "Only whoever set this task, whoever it's assigned to, the position's lead or an admin can change it.",
  TASK_CLOSED: "This task is done or deleted. Reopen it to change it.",
  CANDIDATE_TAG_EXISTS: "Your team already has that tag.",
  CANDIDATE_TAG_RETIRED: "That tag is retired. Restore it in Settings to use it again.",
  CANDIDATE_ASSESSMENT_STALE: "Someone saved this assessment after you opened it. Reload to keep your changes over theirs.",
  ASSESSMENT_UNCONFIRMED_SCORES: "Keep, change or clear every AI draft before you submit this assessment.",
  ASSESSMENT_DRAFT_ALREADY_DECIDED: "Someone has already decided one of these AI drafts. Review the ones still waiting.",
  PERSON_BACKGROUND_STALE: "This profile changed after you opened it. Reload to see the changes.",
  RANKING_SCENARIO_STALE: "Someone saved this scenario after you opened it. Reload to keep your changes over theirs.",
  RANKING_BRIEF_CHANGED: "The brief's competencies changed since you opened this. Reload to see them.",
  DASHBOARD_NOT_FOUND: "That dashboard no longer exists, or it is no longer shared with you.",
  DASHBOARD_READ_ONLY: "Only the person who made this dashboard can change it. Duplicate it to make your own.",
  DASHBOARD_STALE: "This dashboard was changed since you opened it. Reload to see the changes.",
  DASHBOARD_TOO_MANY_WIDGETS: "A dashboard can hold up to 30 charts. Remove one to add another.",
  START_PAGE_UNAVAILABLE: "That page is not available to you. Choose another.",
  CHART_QUERY_NOT_FOUND: "That chart is no longer available. Remove it, or pick a replacement from the library.",
  CHART_TYPE_NOT_ALLOWED: "That chart type doesn't fit this data. Pick another way to show it.",
  CHART_OPTION_INVALID: "That option isn't available for this chart.",
  CHART_UNAVAILABLE: "That chart couldn't be answered just now. Try again in a moment.",
  CANDIDATE_ASSESSMENT_NO_CRITERIA:
    "The brief has no competencies to assess against yet. Add them in the position's Assessment Criteria step.",
  CANDIDATE_ASSESSMENT_NOTHING_OPEN:
    "Every score and section is already your team's. There is nothing left for the AI to draft.",
  CANDIDATE_ASSESSMENT_NOTHING_NEW:
    "Nothing has been filed since the AI last drafted this assessment. Add a note, log a call or upload a document first.",
  AI_ASSESSMENT_DISABLED: "This workspace has turned off AI-drafted assessments. An admin can turn them on in Settings.",
  AI_UNAVAILABLE: "The AI could not answer just now. Try again in a moment.",
  PIPELINE_STAGE_NOT_EMPTY: "This stage still has statuses. Retire them with the stage, or retire them first.",
  PIPELINE_STAGE_REQUIRED: "The pipeline keeps at least one stage.",
  PIPELINE_DEFAULT_IN_PROCESS: "A stage's default status stays in process. Make another status the default first.",
  PIPELINE_STATUS_HELD: "Someone is still on this status. Move them to another status before retiring it.",
  PIPELINE_STATUS_REQUIRED: "The pipeline keeps at least one status in process for new candidates to start at.",
  PIPELINE_LABEL_TAKEN: "That name is already in use.",
  PIPELINE_STATUS_RETIRED: "That status is retired. Ask an admin to restore it in Settings.",
  PIPELINE_ORDER_INVALID: "The pipeline changed meanwhile. Reload and try again.",
  EXIT_REASON_TAKEN: "Your team already has that reason.",
  EXIT_REASON_RETIRED: "That reason is retired. Restore it in Settings to use it again.",
  EXIT_REASON_REQUIRED: "Choose why they left.",
  EXIT_REASON_NOTE_REQUIRED: "Add a note for this reason.",
  EXIT_REASON_NOT_OFFERED: "That reason is not offered for this status. Pick another.",
  PERSON_OWNER_NOT_STAFF: "The owner must be someone on your team.",
  PERSON_DO_NOT_CONTACT: "This person is marked do not contact, so contact lookups are off.",
  PERSON_OBJECTION_HELD: "They objected to being contacted. An admin can lift that from the suppression list in Settings.",
  PERSON_SUPPRESSED: "This person is on your workspace's suppression list, so they can't be added.",
  PERSON_PROCESSING_RESTRICTED:
    "Processing is restricted for this person, so this can't be done until the restriction is lifted.",
  PERSON_PROCESSING_RESTRICTION_NOT_YOURS: "Only the person who restricted processing, or an admin, can lift it.",
  PERSON_RESEARCH_NEEDS_PROFILE: "Add their LinkedIn profile first, so research has a profile to read.",
  PERSON_RESEARCH_REFRESHING: "Their research is already being refreshed. Give it a few minutes.",
  PERSON_ERASE_SEND_IN_FLIGHT: "An email to this person is sending right now. Try again in a minute.",
  SUPPRESSION_UNAVAILABLE: "Your workspace's suppression list can't be checked right now, so nobody can be added. Contact Uncava support.",
  CANDIDATE_PRIVACY_NOT_SET_UP:
    "An admin needs to fill in your firm's privacy details in Settings → Data & retention before notices can go.",
  CONSENT_EVIDENCE_IN_USE: "This file proves a consent, so it stays while the consent does.",
  CONSENT_PROOF_LOCKED: "This note proves a consent answer, so it stays as written. Record a new answer to correct it.",
  PRIVACY_NOTICE_NO_EMAIL: "There's no email address on file for this person.",
  PRIVACY_NOTICE_RECENTLY_SENT: "This person was sent a privacy notice in the last 14 days.",
  PRIVACY_NOTICE_DAILY_LIMIT: "Your workspace has sent today's privacy emails. Try again tomorrow.",
  PRIVACY_LINK_EXPIRED: "This link has expired.",
  CONSENT_REQUESTS_OFF: "Consent requests are off. An admin can turn them on in Settings → Data & retention.",
  CONSENT_ALREADY_GIVEN: "This person has already agreed to what you're asking.",
  CONSENT_RECENTLY_REQUESTED: "This person was asked for consent, or said no, in the last 14 days.",
  SHARE_CLIENT_CONFIDENTIAL: "This position is confidential, so the email can't name the client.",
  // Two uploads raise this — the spreadsheet import and the position description — so the wording
  // stays neutral. Naming one screen's file types here misdescribes the other's refusal, and each
  // dropzone already states what it takes.
  UNSUPPORTED_FILE_TYPE: "That file type is not supported.",
  CUSTOM_COLUMN_NAME_TAKEN: "This position already has a column with that name. Map onto that column instead.",
  TRIAGE_COMPANY_NOT_EDITABLE:
    "This company came from the market export, so its details are not yours to edit.",
  CONTACT_LOOKUP_UNAVAILABLE: "Contact lookup isn't switched on for your workspace. Contact Uncava support to turn it on.",
  CONTACT_LOOKUP_TURNED_OFF:
    "Contact lookup is turned off for this workspace. An admin can turn it on in Settings → Data & retention.",
  // Distinct from a failure on purpose: nothing was written, so the same button works once the
  // account is topped up.
  CONTACT_LOOKUP_NO_CREDITS: "Your workspace has used this period's contact lookup credits. Ask an admin to top them up.",
  CONTACT_LOOKUP_FAILED: "Contact lookup didn't respond — the provider may be busy. Try again in a minute.",
  CONTACT_LOOKUP_NO_PROFILE: "Add this person's LinkedIn profile URL first.",
  PROFILE_LOOKUP_NOT_A_PROFILE: "That isn't a LinkedIn profile link — it should look like linkedin.com/in/…",
  PROFILE_LOOKUP_FAILED: "We couldn't reach LinkedIn research just now. Try again in a moment, or fill in their details below.",
  CONTACT_LIMIT_REACHED: "A profile holds ten email addresses and ten phone numbers at most.",
  INSUFFICIENT_CREDITS: "Your workspace is out of contact credits. Nothing was spent.",
  FAIR_USE_REACHED: "Your team has reached this month's fair use for this feature.",
  TRIAL_ENDED: "Your workspace's trial has ended. Choose a plan to carry on.",
  BILLING_UNAVAILABLE: "Paying online isn't available right now. Use Contact Uncava in Settings → Billing instead.",
  BILLING_PLAN_UNKNOWN: "That plan can't be bought online. Use Contact Uncava in Settings → Billing to choose it.",
  BILLING_PACK_UNKNOWN: "That credit pack is no longer sold. Choose another.",
  SUBSCRIPTION_BILLED_BY_STRIPE: "This workspace already pays through Stripe — change the plan from Invoices & card.",
  SEAT_LIMIT_REACHED: "Every seat your workspace pays for is taken. An admin can add seats through Contact Uncava in Settings → Billing.",
  EXECUTIVE_SOURCING_UNAVAILABLE: "Find executives isn't switched on for your workspace. Contact Uncava support to turn it on.",
  EXECUTIVE_SOURCING_TOO_MANY_COMPANIES: "Too many companies ticked. Find executives takes a limited batch — untick some and try again.",
  EXECUTIVE_SOURCING_IN_PROGRESS: "A Find executives run is already in progress for this position.",
  PEOPLE_SEARCH_UNAVAILABLE: "People search isn't switched on for your workspace. Contact Uncava support to turn it on.",
  // Nothing was bought, so the same button works once the account is topped up.
  PEOPLE_SEARCH_NO_CREDITS: "Your workspace has used this period's people search credits. Ask an admin to top them up.",
  PEOPLE_SEARCH_FAILED: "People search didn't respond — the provider may be busy. Try again in a minute.",
  PEOPLE_SEARCH_REJECTED: "People search couldn't run that filter. Loosen or change it and try again.",
  PEOPLE_SEARCH_EMPTY_FILTER: "Add at least one filter before searching.",
  PEOPLE_SEARCH_PERSON_UNKNOWN: "That person is no longer in the results. Search again and add them from there.",
  MAILBOX_UNAVAILABLE: "Outreach email isn't switched on for your workspace. Contact Uncava support to turn it on.",
  ZOOM_UNAVAILABLE: "Zoom isn't set up for your workspace. Ask an admin to set it up in Settings → Integrations.",
  ZOOM_NOT_CONNECTED: "Connect Zoom first.",
  ZOOM_RECONNECT_NEEDED: "Your Zoom account needs reconnecting.",
  ZOOM_CONNECT_CANCELLED: "Zoom was not connected.",
  ZOOM_CONNECT_FAILED: "Zoom could not be connected. Try again.",
  INTEGRATION_ENCRYPTION_UNAVAILABLE: "Your own app's keys can't be stored for your workspace yet. Use the shared app for now, or contact Uncava support.",
  INTEGRATION_SHARED_APP_UNAVAILABLE: "Uncava's shared app isn't available for this provider yet. Use your own app instead.",
  INTEGRATION_KEYS_REFUSED: "The provider refused these keys. Nothing was saved.",
  INTEGRATION_PROVIDER_UNREACHABLE:
    "We couldn't get an answer from the provider about these keys. Nothing was saved — try again in a moment.",
  MAILBOX_PROVIDER_UNSUPPORTED: "That kind of mailbox can't be connected.",
  MAILBOX_NOT_CONNECTED: "Connect your mailbox first.",
  MAILBOX_RECONNECT_NEEDED: "Your mailbox needs reconnecting before it can send.",
  MAILBOX_CONNECT_EXPIRED: "That connection attempt expired. Start again.",
  MAILBOX_CONNECT_FAILED: "Your mailbox couldn't be connected. Try again.",
  MAILBOX_READ_NOT_GRANTED:
    "Uncava needs to see replies to stop a sequence. Connect again and allow it to read the replies to its emails.",
  MAILBOX_SEND_FAILED: "The email couldn't be sent. Try again in a moment.",
  OUTREACH_SEQUENCE_IN_USE: "People are on this sequence, so it can't be deleted.",
  OUTREACH_SEQUENCE_STEPS_FIXED: "People are on this sequence, so steps can't be added or removed. Reload to see its steps.",
  OUTREACH_PERSON_SKIPPED: "Someone you chose can no longer be added. Go back and review the list.",
  OUTREACH_ALREADY_ENROLLED: "Someone you chose is already in a sequence on this position.",
  OUTREACH_ADDRESS_NOT_ON_FILE: "That address isn't on file for this person.",
  OUTREACH_NOT_RUNNING: "This sequence has already ended.",
  MEETING_DO_NOT_CONTACT: "This person is marked do not contact.",
  MEETING_SLOT_TAKEN: "That time is no longer free. Pick another.",
  MEETING_SLOT_INVALID: "That time can't be booked. Pick one from the grid.",
  MEETING_BOOK_FAILED: "The invite couldn't be sent. Check your calendar before trying again.",
  MEETING_BOOK_UNCONFIRMED: "The invite was sent, but your calendar didn't confirm it. Refresh before booking again.",
  MEETING_CALENDAR_UNAVAILABLE: "Your calendar couldn't be read. Try again in a moment, or reconnect your mailbox if it keeps failing.",
  MEETING_NOT_EDITABLE: "This call can only be changed from the calendar it's on.",
  MEETING_NOT_YOURS: "Only the person whose calendar holds this call can change it.",
  MEETING_UPDATE_FAILED: "The call couldn't be changed. Check your calendar before trying again.",
  MEETING_GONE: "This call is no longer on your calendar.",
  NOTETAKER_NOT_OFFERED: "The Notetaker isn't set up for your workspace.",
  NOTETAKER_NO_JOIN_LINK: "This call has no video link for the Notetaker to join.",
  NOTETAKER_NOT_YOUR_CALL: "Only someone whose calendar holds this call can send the Notetaker to it.",
  NOTETAKER_MEETING_OVER: "This call has already ended.",
  NOTETAKER_ALREADY_SCHEDULED: "A Notetaker is already set to record this call.",
  NOTETAKER_NOT_CHANGEABLE: "This Notetaker can no longer be changed. Reload to see where it got to.",
  NOTETAKER_SEND_FAILED: "The Notetaker couldn't be sent. Try again in a moment.",
  NOTETAKER_BUSY: "No Notetaker is free this moment. Try again in half a minute.",
  NOTETAKER_LINK_IN_USE: "An earlier call on this link is still under way. Send the Notetaker once it has ended.",
  NOTETAKER_NOT_RECORDING: "The Notetaker isn't recording this call. Remove it if it's still waiting to be let in.",
  NOTETAKER_END_FAILED: "The Notetaker couldn't be stopped, and it's still recording. Try again in a moment.",
  NOTETAKER_TRANSCRIPT_GONE: "This call's transcript is no longer kept.",
  NOTETAKER_NOT_READY: "The notes from this call aren't filed yet.",
  NOTETAKER_SUGGESTIONS_RUNNING: "This call's transcript is already being read. It'll be ready in a moment.",
  NOTETAKER_SUGGESTION_DECIDED: "Someone already decided this change.",
  NOTETAKER_SUGGESTION_UNAVAILABLE: "This change can't be made any more. The record changed since the call.",
  NOTETAKER_COPILOT_LOCKED: "Live copilot can only be changed before the Notetaker joins the call.",
  NOTETAKER_COPILOT_OFF: "This call has no live copilot.",
  NOTETAKER_COPILOT_NOT_YOURS: "Only the person who switched on the copilot, a lead or an admin can stop it.",
  NOTETAKER_COPILOT_SWITCH_NOT_YOURS: "Only the person who sent the Notetaker can change its copilot.",
  NOTETAKER_RECORDING_NOT_YOURS: "Only the person who sent the Notetaker can download its recording.",
  NOTETAKER_RECORDING_GONE: "This call's recording is no longer kept.",
  NOTETAKER_RECORDING_UNAVAILABLE: "The recording could not be fetched. Try again.",
  INTERVIEW_PLAN_DRAFTING: "These questions are already being prepared. They'll be ready in a moment.",
  WORKSPACE_NOT_FOUND: "That workspace isn't available to you any more.",
  NOT_A_MEMBER: "That workspace isn't available to you any more.",
  NOT_FOUND: "That item no longer exists. Reload to see the latest.",
  TRIAGE_COMPANY_ALREADY_HELD: "This position already has a company with that name.",
  TRIAGE_BULK_SCOPE_TOO_LARGE: "More companies are ticked than one change can take. Untick some, then try again.",
  TRIAGE_COMPANY_HAS_EXECUTIVES:
    "Executives are mapped at this company, so nothing was removed. Check who is there, then try again.",
  IMPORT_FILE_UNREADABLE: "That file couldn't be read as a table. Check it has a header row, then try again.",
  IMPORT_ENRICHMENT_TOO_LARGE:
    "That file has too many LinkedIn links to enrich in one import. Untick enrichment to import it.",
  MAILBOX_CONNECT_CANCELLED: "Your mailbox was not connected.",
  OUTREACH_BOOKING_LINK_UNAVAILABLE:
    "Booking links aren't available for your mailbox. Remove the booking link from the emails to start this sequence.",
  OUTREACH_DAILY_CAP_REACHED: "You've sent today's emails from this mailbox. Schedule this one for tomorrow.",
  OUTREACH_DO_NOT_CONTACT: "This person is marked do not contact.",
  OUTREACH_THREAD_UNAVAILABLE: "There's no email thread from your mailbox to reply in. Send a new email instead.",
  OUTREACH_MESSAGE_NOT_SCHEDULED: "This email is no longer waiting to be sent.",
  OUTREACH_MESSAGE_NOT_YOURS: "Only the person who wrote this email can cancel it.",
  OUTREACH_TOO_MANY_ATTACHMENTS: "That's more files than one email can carry.",
  OUTREACH_ATTACHMENTS_TOO_LARGE: "These files are too large to send together.",
  OUTREACH_BOOKING_LINK_FAILED: "Your booking page couldn't be set up, so nothing was sent. Try again in a moment.",
  OAUTH_GRANT_NOT_FOUND: "That app is already disconnected. Reload to see the current list.",
  TASK_PRESET_EXISTS: "Your team already has that preset.",
};

/** Every message above is the shipped text of an error a super admin may reword (Platform → Wording), by its code. */
const errorWording = defineWording(
  "errors",
  { page: "Errors" },
  Object.fromEntries(
    Object.entries(MESSAGES).map(([code, text]) => [code, { kind: "error", text: text as string, area: code } satisfies WordingEntrySpec]),
  ),
);

function errorMessageOf(code: string): string | undefined {
  return errorWording.has(code) ? errorWording.text(code) : undefined;
}

/**
 * Everything the server can reject about an email address, all of which belong under the email field
 * rather than in a banner above the form — a consumer address, a disposable one, a domain with no
 * mailbox behind it, one already registered.
 */
export const EMAIL_FIELD_ERROR_CODES: readonly ApiErrorCode[] = [
  "EMAIL_NOT_WORK_ADDRESS",
  "EMAIL_DISPOSABLE",
  "EMAIL_UNDELIVERABLE",
  "EMAIL_ALREADY_REGISTERED",
];

/** What an act that first had to save the screen's edits says when that save was refused. */
export const UNSAVED_CHANGES_MESSAGE = "Couldn't save your last change. Check your connection and try again.";

/**
 * Codes whose server detail is itself the message: a fixed sentence the server opts in
 * (`ApiException.userFacing`) because it names a number or a reason no fixed line here could — a limit,
 * a count, which part of a file failed — or an auth sentence kept deliberately vague in one place.
 */
export const DETAIL_ALLOWED: ReadonlySet<ApiErrorCode> = new Set<ApiErrorCode>([
  "VALIDATION_FAILED",
  "CONFLICT",
  "BULK_ADD_SCOPE_TOO_LARGE",
  "TRIAGE_BULK_SCOPE_TOO_LARGE",
  "FILE_TOO_LARGE",
  "REQUEST_TOO_LARGE",
  "IMPORT_TOO_MANY_ROWS",
  "CUSTOM_COLUMN_LIMIT_REACHED",
  "TEMPLATE_FILE_UNREADABLE",
  "POSITION_DOCUMENT_UNREADABLE",
  "ACCOUNT_LOCKED",
  "EMAIL_ALREADY_REGISTERED",
  "EMAIL_UNDELIVERABLE",
  "EMAIL_DISPOSABLE",
  "TOKEN_INVALID",
  "TOKEN_EXPIRED",
  "INVITATION_INVALID",
  "INVITATION_EXPIRED",
  "REFRESH_TOKEN_INVALID",
  "REFRESH_TOKEN_REUSED",
  "CSRF_TOKEN_INVALID",
]);

const GENERIC_MESSAGE = "Something went wrong. Try again.";

/**
 * Wording for a failure: our copy for the code, the server's detail only for an allow-listed code, and
 * otherwise a line carrying the request's reference so support can find it in the logs.
 */
export function messageFor(error: unknown): string {
  if (error instanceof AutosaveFailedError) return UNSAVED_CHANGES_MESSAGE;
  if (!(error instanceof ApiRequestError)) return GENERIC_MESSAGE;
  const known = errorMessageOf(error.code);
  if (known) return known;
  const namedField = firstFieldError(error);
  if (namedField) return namedField;
  if (DETAIL_ALLOWED.has(error.code as ApiErrorCode) && error.problem.detail) return error.problem.detail;
  return unexpectedFailureMessage(error.problem.correlationId);
}

/**
 * A refusal that named its field, worded for a screen that has no input to put it under: "Responsibilities:
 * At most 20". Without this, "One or more fields are invalid" points at nothing.
 */
function firstFieldError(error: ApiRequestError): string | null {
  if (error.code !== "VALIDATION_FAILED") return null;
  const [key, message] = Object.entries(error.fieldErrors)[0] ?? [];
  if (!key || !message) return null;
  return `${fieldLabelOf(key)}: ${message}`;
}

/** `steps[1].subject` → "Subject"; `positionTitle` → "Position title". */
export function fieldLabelOf(serverKey: string): string {
  const leaf = serverKey.replace(/\[\d+\]/g, "").split(".").pop() ?? serverKey;
  const words = leaf.replace(/([a-z0-9])([A-Z])/g, "$1 $2").toLowerCase();
  return words.charAt(0).toUpperCase() + words.slice(1);
}

function unexpectedFailureMessage(correlationId: string | undefined): string {
  if (!correlationId || correlationId === "none") return GENERIC_MESSAGE;
  return `Something went wrong on our side. Try again, or contact support and quote reference ${correlationId}.`;
}

/** The sentence for a code that arrived without a response, such as a redirect's `?error=`. */
export function messageForCode(code: string): string {
  return errorMessageOf(code) ?? GENERIC_MESSAGE;
}

/** The code of a failed request, if it was one — for switching on special-cased failures. */
export function codeOf(error: unknown): ApiErrorCode | null {
  return error instanceof ApiRequestError ? (error.code as ApiErrorCode) : null;
}
