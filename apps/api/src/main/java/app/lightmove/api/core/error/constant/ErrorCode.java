package app.lightmove.api.core.error.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import org.springframework.http.HttpStatus;

/** Every failure the API can report, as a stable code the frontend switches on — never on the message. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "One or more fields are invalid"),

    /**
     * The single answer to wrong password, no such account and provider-only account: distinguishing
     * them is an account-enumeration oracle. The audit log records which case it was.
     */
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password"),

    /** Every address, until single sign-on ships: an answer that varied would say which firms are customers. */
    SSO_NOT_CONFIGURED(HttpStatus.NOT_FOUND, "We couldn't find an SSO account for that email"),

    ACCOUNT_LOCKED(HttpStatus.LOCKED, "Too many failed attempts. Try again later"),
    ACCOUNT_SUSPENDED(HttpStatus.FORBIDDEN, "This account has been suspended"),
    EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN, "Please verify your email address to continue"),

    /** Travels as {@code ?error=} on the redirect to the login screen, never in a response body. */
    OAUTH_FAILED(HttpStatus.UNAUTHORIZED, "Sign-in did not complete. Please try again"),

    /** Declined at the consent screen; kept apart from {@link #OAUTH_FAILED} so the SPA shows nothing. */
    OAUTH_CANCELLED(HttpStatus.UNAUTHORIZED, "Sign-in was cancelled"),

    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT, "An account with this email already exists"),
    EMAIL_UNDELIVERABLE(HttpStatus.BAD_REQUEST, "This email address does not appear to exist"),
    EMAIL_DISPOSABLE(HttpStatus.BAD_REQUEST, "Please use your work email address"),

    /** A consumer provider (gmail, outlook…). The domain must name a company — it is the organisation. */
    EMAIL_NOT_WORK_ADDRESS(HttpStatus.BAD_REQUEST,
            "Please sign up with your work email. Uncava is for search firms, and your email domain identifies your organization"),

    ALREADY_IN_WORKSPACE(HttpStatus.CONFLICT, "You already belong to a workspace"),

    /** The deployment names a data processing agreement, and the founder did not accept it. Nothing was created. */
    DPA_ACCEPTANCE_REQUIRED(HttpStatus.BAD_REQUEST, "Accept the Data Processing Agreement to create the workspace"),
    /** The sheet showed a version of the agreement that is no longer current (#1332): read the new one. */
    DPA_VERSION_OUTDATED(HttpStatus.CONFLICT, "The Data Processing Agreement has changed. Read the current version"),

    TOKEN_INVALID(HttpStatus.BAD_REQUEST, "This link is not valid"),
    TOKEN_EXPIRED(HttpStatus.BAD_REQUEST, "This link has expired"),

    /** A first provider sign-in's terms step, past its ten minutes or already used. Nothing was created. */
    REGISTRATION_EXPIRED(HttpStatus.GONE, "This sign-up has expired. Sign in with your provider again"),

    /** The terms changed again between the sheet opening and the tick: the person must read the new ones. */
    TERMS_VERSION_OUTDATED(HttpStatus.CONFLICT, "Our terms changed again while this was open. Reload to read them"),

    REFRESH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "Your session has ended. Please sign in again"),
    /** Reuse of a rotated token. The family is already dead by the time this reaches the client. */
    REFRESH_TOKEN_REUSED(HttpStatus.UNAUTHORIZED, "Your session was ended for security reasons. Please sign in again"),

    /** Plain where {@link #INVALID_CREDENTIALS} is vague: the caller is already the authenticated owner. */
    CURRENT_PASSWORD_INVALID(HttpStatus.BAD_REQUEST, "That is not your current password"),

    /** Provider-only account: attaching a password is the reset flow's job, which proves the mailbox first. */
    PASSWORD_NOT_SET(HttpStatus.CONFLICT, "This account signs in with a provider and has no password to change"),

    /**
     * Every refusal of a two-factor code: wrong, replayed, an expired or spent challenge, a locked account. Only
     * the password's holder reaches this step, so it may name the code; it must not say which of those it was.
     */
    MFA_CODE_INVALID(HttpStatus.BAD_REQUEST, "That code didn't work. Check your authenticator app and try again"),

    MFA_ALREADY_ENABLED(HttpStatus.CONFLICT, "Two-factor authentication is already on"),
    MFA_NOT_ENABLED(HttpStatus.CONFLICT, "Two-factor authentication is not on"),

    /** The setup's secret is gone (another tab started over, or it was turned on there); the QR shown is stale. */
    MFA_SETUP_NOT_STARTED(HttpStatus.CONFLICT, "Start setting up two-factor authentication again"),

    /** Not offered: switched off, or nowhere to keep the secret encrypted. */
    MFA_UNAVAILABLE(HttpStatus.CONFLICT, "Two-factor authentication is not available yet"),

    /** A person with no password proves it is them by having signed in moments ago. */
    MFA_SIGN_IN_AGAIN(HttpStatus.CONFLICT, "Sign out and back in, then turn on two-factor authentication within 10 minutes"),

    /**
     * A super admin with no factor, where the deployment requires one (#1313). Answered only to a holder of the
     * platform action asked for: anyone else gets the 404 that hides the route.
     */
    PLATFORM_TWO_FACTOR_REQUIRED(HttpStatus.FORBIDDEN, "Set up two-factor authentication to use the platform console"),

    /** A high-impact platform action with no code entered inside the step-up window: the SPA asks for one and retries. */
    PLATFORM_STEP_UP_REQUIRED(HttpStatus.FORBIDDEN, "Enter a code from your authenticator app to continue"),

    /** A prompt edit that drops, adds or breaks a variable the code fills on every call. Carried on {@code body}. */
    PROMPT_CONTRACT_BROKEN(HttpStatus.BAD_REQUEST, "This prompt must keep its variables exactly as written"),

    /** A version saved on a model that is off the catalogue, retired, or cannot do what the prompt needs. */
    PROMPT_MODEL_UNAVAILABLE(HttpStatus.BAD_REQUEST, "That model can't be used for this prompt"),

    /** Try it on a prompt that has no fictional input to run on. */
    PROMPT_TRIAL_UNAVAILABLE(HttpStatus.CONFLICT, "This prompt can't be tried here yet"),

    /** Putting live the version that already serves. */
    PROMPT_ALREADY_LIVE(HttpStatus.CONFLICT, "That version is already live"),

    /** The prompt has no eval subject, so nothing can check a case's shape or run one. */
    EVAL_SUBJECT_UNAVAILABLE(HttpStatus.CONFLICT, "Cases can't be added for this prompt yet"),

    /** A commit of a file whose preview named rows that cannot be imported. Nothing was added. */
    EVAL_IMPORT_INVALID(HttpStatus.BAD_REQUEST, "Some rows cannot be imported. Fix the file and choose it again"),

    /** One run goes at a time, platform-wide: a second start is refused, never queued. */
    EVAL_RUN_IN_PROGRESS(HttpStatus.CONFLICT, "Another run is going. Wait for it to end, or cancel it"),

    /** The run would make more model calls than one run may. */
    EVAL_RUN_TOO_LARGE(HttpStatus.BAD_REQUEST, "That run would make more calls than one run may"),

    /** The dataset holds no case in use in the chosen split. */
    EVAL_NO_CASES(HttpStatus.BAD_REQUEST, "That dataset has no cases in that split"),

    /** Label pairs are drawn from finished runs on the dev cases, and there are too few answers there to draw from. */
    EVAL_CALIBRATION_NO_PAIRS(HttpStatus.CONFLICT, "Finish a run on this dataset's dev cases first"),

    /** The judge is checked against a whole set of labels: some pair still has a criterion with no pick. */
    EVAL_CALIBRATION_INCOMPLETE(HttpStatus.CONFLICT, "Label every pair before checking the judge"),

    /** One check of a rubric goes at a time. */
    EVAL_JUDGE_CHECK_IN_PROGRESS(HttpStatus.CONFLICT, "The judge is being checked already"),

    /** Resetting an application variable that nothing overrides. */
    PLATFORM_SETTING_NOT_CHANGED(HttpStatus.CONFLICT, "That value is already on its default"),

    /** A wording edit that drops, adds or breaks a {placeholder} the code fills for each reader. Carried on {@code text}. */
    WORDING_PLACEHOLDERS_CHANGED(HttpStatus.BAD_REQUEST, "Keep the words in braces exactly as written"),

    /** A wording edit naming a vendor, an internal word or the old product name. Carried on {@code text}. */
    WORDING_FORBIDDEN_WORD(HttpStatus.BAD_REQUEST, "That word can't appear on screen"),

    /** Publishing with no draft saved. */
    WORDING_NOTHING_TO_PUBLISH(HttpStatus.CONFLICT, "There are no drafts to publish"),

    /** A draft written against shipped text a release has since changed, or a text the release no longer has. */
    WORDING_DRAFT_OUTDATED(HttpStatus.CONFLICT, "Some drafts were written against wording that has since changed"),

    /** Publishing drafts that each already say what serves now; carries their {@code keys}. */
    WORDING_DRAFTS_CHANGE_NOTHING(HttpStatus.CONFLICT, "These drafts already say what serves now"),

    /** Putting live the wording release that already serves. */
    WORDING_ALREADY_LIVE(HttpStatus.CONFLICT, "That release is already live"),

    /** Putting live a release whose new edits today's rules refuse, as a word banned since; carries {@code keys}. */
    WORDING_RELEASE_BREAKS_RULES(HttpStatus.CONFLICT, "That release has wording the rules no longer allow"),

    /** An objection to a sub-processor change on or after the day it took effect. */
    SUBPROCESSOR_NOTICE_CLOSED(HttpStatus.CONFLICT,
            "This change has already taken effect, so it can no longer be objected to"),

    MIGRATION_FIRM_NOT_ELIGIBLE(HttpStatus.CONFLICT, "That workspace cannot take a migration"),

    MIGRATION_UPLOAD_NOT_OPEN(HttpStatus.CONFLICT, "This upload is no longer open. Choose the file again"),

    MIGRATION_BUNDLE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "That file is larger than a migration takes"),

    MIGRATION_PART_INVALID(HttpStatus.BAD_REQUEST, "Part of the file did not arrive whole. Choose the file again"),

    MIGRATION_UPLOAD_INCOMPLETE(HttpStatus.CONFLICT, "Some of the file has not arrived. Choose the file again"),

    /** A new upload while the last one is being checked: the check would stage a file that is no longer there. */
    MIGRATION_CHECK_RUNNING(HttpStatus.CONFLICT, "The file is being checked. Upload another once the check is done"),

    /** Account deletion, by a person with no password: the proof is a sign-in moments ago, as for two-factor. */
    ACCOUNT_SIGN_IN_AGAIN(HttpStatus.CONFLICT, "Sign in again, then delete your account within 10 minutes"),

    /**
     * Carries {@code soleAdminOf} (workspaces, id and name) and {@code soleLeadOf} (live positions, with their
     * workspace): what the person must hand over before their account can go, since nobody else could.
     */
    ACCOUNT_HANDOVER_REQUIRED(HttpStatus.CONFLICT,
            "Hand over the workspaces you are the only admin of, and the positions you are the only lead of, first"),

    /** Also served for a session belonging to somebody else — a 403 would confirm the id names a real one. */
    SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "That session is no longer active"),

    CURRENT_SESSION_NOT_REVOCABLE(HttpStatus.CONFLICT, "Use sign out to end the session you are using"),

    WORKSPACE_NOT_FOUND(HttpStatus.NOT_FOUND, "Workspace not found"),

    /** Also served for a workspace that does not exist: a 403 would confirm it is real. */
    NOT_A_MEMBER(HttpStatus.NOT_FOUND, "Workspace not found"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "You do not have permission to do this"),

    INVITATION_INVALID(HttpStatus.BAD_REQUEST, "This invitation is not valid"),
    INVITATION_EXPIRED(HttpStatus.BAD_REQUEST, "This invitation has expired"),
    INVITATION_EMAIL_NOT_SENT(HttpStatus.BAD_GATEWAY, "The invitation email could not be sent"),

    LAST_ADMIN(HttpStatus.CONFLICT, "A workspace must keep at least one admin"),

    MEMBER_LEADS_PROJECTS(HttpStatus.CONFLICT,
            "This member is the only lead on active projects. Hand those over first"),

    /** Carries {@code clientId}: the live record holding the name, or the universe company, for the caller to reuse. */
    CLIENT_ALREADY_EXISTS(HttpStatus.CONFLICT, "A client with this name already exists"),

    /** Carries {@code positionIds}: the live positions to archive first, never archived out from under. */
    CLIENT_HAS_LIVE_POSITIONS(HttpStatus.CONFLICT, "Archive this client's open positions first"),

    CLIENT_ARCHIVED(HttpStatus.CONFLICT, "This client is archived. Restore it first"),

    /** Kept apart from {@link #CLIENT_ALREADY_EXISTS}, whose caller reuses the record it names from the live list. */
    CLIENT_NAME_ARCHIVED(HttpStatus.CONFLICT, "An archived client has this name. Restore it instead"),

    /** The universe company an archived record was picked as, whatever that record is called now. */
    CLIENT_COMPANY_ARCHIVED(HttpStatus.CONFLICT, "An archived client is this company. Restore it instead"),

    PROJECT_LAST_LEAD(HttpStatus.CONFLICT, "A project must keep at least one lead"),

    /** Nothing is written: the caller narrows the filter and tries again. */
    BULK_ADD_SCOPE_TOO_LARGE(HttpStatus.CONFLICT,
            "This filter matches more companies than one bulk add may take"),

    /** Nothing is written: the caller ticks fewer companies and tries again. */
    TRIAGE_BULK_SCOPE_TOO_LARGE(HttpStatus.CONFLICT,
            "More companies are ticked than one change may take"),

    /** Distinct from CONFLICT so the screen can name the company rather than offer a futile retry. */
    TRIAGE_COMPANY_ALREADY_HELD(HttpStatus.CONFLICT,
            "This mandate already holds a company with that name"),

    /** A market company's fields are the export's snapshot; editing them would make the Source badge lie. */
    TRIAGE_COMPANY_NOT_EDITABLE(HttpStatus.CONFLICT,
            "A company taken from the market cannot be edited"),

    /** Removing a company takes everyone mapped at it; more are mapped than the caller warned about. */
    TRIAGE_COMPANY_HAS_EXECUTIVES(HttpStatus.CONFLICT,
            "Executives are mapped at this company; removing it would remove them too"),

    /**
     * Same name at the same company (or anywhere, for an employer outside the universe), or a LinkedIn
     * profile already mapped. Distinct from CONFLICT so the drawer can mark the name field.
     */
    CANDIDATE_ALREADY_MAPPED(HttpStatus.CONFLICT,
            "This mandate already maps someone with that name"),

    /**
     * A hand-typed add names someone the workspace already holds at that employer, by name alone. The
     * body's {@code personIds} are who; the drawer asks, then resends naming one or adding a new person.
     */
    CANDIDATE_POSSIBLE_DUPLICATE(HttpStatus.CONFLICT,
            "Your team already has someone with that name at that employer"),

    /** The dialog named one person, but the LinkedIn profile or email typed is another's. */
    CANDIDATE_KEYS_NAME_ANOTHER(HttpStatus.CONFLICT,
            "The LinkedIn profile or email typed belongs to someone else in your candidates"),

    STRATEGY_SEARCH_NAME_TAKEN(HttpStatus.CONFLICT,
            "A search with that name is already saved here"),

    WORKSPACE_NAME_MISMATCH(HttpStatus.BAD_REQUEST,
            "Type the workspace name exactly to confirm deletion"),

    ARCHIVE_NAME_MISMATCH(HttpStatus.BAD_REQUEST, "Type the name exactly to confirm archiving"),

    /** Outreach on an archived position is stopped, and nothing new may start there until it is restored. */
    PROJECT_ARCHIVED(HttpStatus.CONFLICT, "This position is archived. Restore it to start outreach"),

    /** A database constraint fired ahead of its service-level pre-check — two requests raced. */
    CONFLICT(HttpStatus.CONFLICT, "That conflicts with something that already exists. Try again"),

    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please slow down"),

    /** Distinct from FORBIDDEN: the SPA recovers by re-fetching {@code /auth/csrf} and retrying. */
    CSRF_TOKEN_INVALID(HttpStatus.FORBIDDEN, "Your session needs refreshing. Please try again"),

    NOT_FOUND(HttpStatus.NOT_FOUND, "Not found"),

    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "That method is not supported on this endpoint"),

    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "That content type is not supported"),

    NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "No representation matches what you asked to accept"),

    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "That file is too large"),

    REQUEST_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "That request is too large"),
    MCP_REQUEST_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "That request is too large"),

    UNSUPPORTED_FILE_TYPE(HttpStatus.BAD_REQUEST, "That file type is not supported"),

    /** The file type was right but the contents are not a table: no header row, corrupt, ragged rows. */
    IMPORT_FILE_UNREADABLE(HttpStatus.BAD_REQUEST,
            "That file could not be read as a table. Check it has a header row."),

    /** Refused whole rather than truncated, which would silently drop part of the list. */
    IMPORT_TOO_MANY_ROWS(HttpStatus.PAYLOAD_TOO_LARGE,
            "That file has more rows than one import can take"),

    /** More LinkedIn links than one import enriches on its own; the same file imports with the box unticked. */
    IMPORT_ENRICHMENT_TOO_LARGE(HttpStatus.UNPROCESSABLE_CONTENT,
            "That file has too many LinkedIn links to enrich in one import"),

    CUSTOM_COLUMN_NAME_TAKEN(HttpStatus.CONFLICT,
            "This mandate already has a column with that name"),

    CUSTOM_COLUMN_LIMIT_REACHED(HttpStatus.CONFLICT,
            "This position has as many custom columns as it can hold"),

    /** A template save carrying an older version than the row's: someone else saved it first. */
    TEMPLATE_STALE(HttpStatus.CONFLICT,
            "Someone saved this template after you opened it. Reload to see their version"),

    /** The template an unrecognised role title is drafted from; without it a mandate starts blank. */
    TEMPLATE_FALLBACK_REQUIRED(HttpStatus.CONFLICT,
            "The fallback template cannot be archived or hidden"),

    TEMPLATE_FILE_UNREADABLE(HttpStatus.BAD_REQUEST,
            "That file isn't an Uncava template file. Export templates from Uncava and import that file"),

    /** All or nothing: no template in the file is written. */
    TEMPLATE_IMPORT_INVALID(HttpStatus.BAD_REQUEST,
            "Some templates in that file are invalid, so none were imported"),

    /** Encrypted, no text layer, a legacy {@code .doc}, or an unknown format. */
    POSITION_DOCUMENT_UNREADABLE(HttpStatus.BAD_REQUEST,
            "That document could not be read. Save it as .docx or PDF, with a text layer, and try again."),

    /** No provider configured, or it refuses our key: both an operator's problem, so they read the same. */
    CONTACT_LOOKUP_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE,
            "Contact lookup is not available on this deployment"),

    /** The workspace's admin turned lookup off (#1480). Nothing was asked or charged. */
    CONTACT_LOOKUP_TURNED_OFF(HttpStatus.CONFLICT, "Contact lookup is turned off for this workspace"),

    /** Not SERVICE_UNAVAILABLE, which reads as "try again shortly": a monthly quota will not refill shortly. */
    CONTACT_LOOKUP_NO_CREDITS(HttpStatus.CONFLICT,
            "Contact lookup has no credits left this period"),

    CONTACT_LOOKUP_FAILED(HttpStatus.BAD_GATEWAY,
            "Contact lookup did not answer. Try again in a moment"),

    /** Contacts are keyed on a LinkedIn profile; refused before anything is spent. */
    CONTACT_LOOKUP_NO_PROFILE(HttpStatus.CONFLICT,
            "Add this person's LinkedIn profile URL first"),

    CONTACT_LIMIT_REACHED(HttpStatus.CONFLICT,
            "A profile holds ten email addresses and ten phone numbers at most"),

    /** The Add form's profile lookup reads a person's page, never a company's or a search's; refused before any spend. */
    PROFILE_LOOKUP_NOT_A_PROFILE(HttpStatus.BAD_REQUEST,
            "That is not a LinkedIn profile URL"),

    PROFILE_LOOKUP_FAILED(HttpStatus.BAD_GATEWAY,
            "Profile research did not answer. Try again in a moment"),

    /** Another person in the workspace is that LinkedIn profile; the mandate may map them instead. */
    PERSON_PROFILE_HELD(HttpStatus.CONFLICT,
            "Another candidate in this workspace already has that LinkedIn profile"),

    /** A note may be changed or removed by its author, or by a workspace admin. */
    PERSON_NOTE_NOT_YOURS(HttpStatus.FORBIDDEN, "Only the person who wrote this note, or an admin, can change it"),

    /** A note on a company, likewise: its author's, or a workspace admin's. */
    COMPANY_NOTE_NOT_YOURS(HttpStatus.FORBIDDEN, "Only the person who wrote this note, or an admin, can change it"),

    /** The same file is already on this person; the body names the document and version holding it. */
    PERSON_DOCUMENT_DUPLICATE(HttpStatus.CONFLICT, "That file is already on this candidate"),

    /** A document or version may be removed by whoever uploaded it, or by a workspace admin. */
    PERSON_DOCUMENT_NOT_YOURS(HttpStatus.FORBIDDEN, "Only the person who uploaded this, or an admin, can remove it"),

    /** Past lightmove.person-documents' ceilings on documents per person or versions per document. */
    PERSON_DOCUMENT_LIMIT(HttpStatus.CONFLICT, "This candidate has reached the limit for documents"),

    /** No converter on this deployment, or it did not answer in time: nothing about the file, so worth a retry. */
    DOCUMENT_PDF_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE,
            "The PDF could not be made just now. Try again in a moment, or download the original"),

    /** The converter refused this file: password-protected, damaged, or too large to turn into a PDF. */
    DOCUMENT_PDF_NOT_CONVERTIBLE(HttpStatus.UNPROCESSABLE_CONTENT,
            "This file could not be turned into a PDF. Download the original instead"),

    /** Only a Word, ODT or RTF file converts; a PDF is served as it is, and an image or text file not at all. */
    DOCUMENT_PDF_FORMAT_UNSUPPORTED(HttpStatus.BAD_REQUEST,
            "Only Word, ODT and RTF documents can be downloaded as a PDF"),

    /** A report logo that is not a PNG or JPEG this server can read, or claims a raster too large to decode. */
    REPORT_LOGO_UNREADABLE(HttpStatus.BAD_REQUEST, "That logo could not be read. Use a PNG or JPEG"),

    REPORT_LOGO_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "That logo is over 2 MB"),

    /** A report template that is not a Word file: a PDF, or another format by its bytes. */
    REPORT_TEMPLATE_NOT_WORD(HttpStatus.BAD_REQUEST, "Upload the Word version of this template (.docx)"),

    REPORT_TEMPLATE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "That template is over 10 MB"),

    /** A macro-enabled file: the code is never kept, and the file without it is not what was uploaded. */
    REPORT_TEMPLATE_HAS_MACROS(HttpStatus.BAD_REQUEST,
            "That template holds macros. Save it as a plain Word document (.docx) and upload it again"),

    /** A .docx whose package cannot be opened: damaged, or past the bounds a stranger's file is held to. */
    REPORT_TEMPLATE_UNREADABLE(HttpStatus.BAD_REQUEST, "That Word file could not be opened"),

    /** A file uploaded with tags in it, some of which Uncava does not fill; {@code tags} names them. */
    REPORT_TEMPLATE_TAGS_UNKNOWN(HttpStatus.BAD_REQUEST, "Some of the template's tags are not ones Uncava fills"),

    /** A file uploaded with tags in it that do not pair up. */
    REPORT_TEMPLATE_TAGS_BROKEN(HttpStatus.BAD_REQUEST, "The template's tags do not pair up"),

    /** Publish asked of a template with parts left to confirm, or a preview of one whose reading failed. */
    REPORT_TEMPLATE_NOT_READY(HttpStatus.CONFLICT, "This template is not ready yet"),

    /** A change, publish or preview asked of a template whose file is still being read. */
    REPORT_TEMPLATE_BEING_READ(HttpStatus.CONFLICT, "This template is still being read"),

    /** A reading asked of a file uploaded with its own tags: they change in Word, and the file is replaced. */
    REPORT_TEMPLATE_TAGGED_BY_HAND(HttpStatus.CONFLICT,
            "This template carries its own tags. Change them in Word and replace the file"),

    /** A draft template made the default: new reports start only in a published one. */
    REPORT_TEMPLATE_NOT_PUBLISHED(HttpStatus.CONFLICT, "Publish this template before making it the default"),

    /** Past the uploaded templates a workspace keeps ({@code ReportTemplateService.MOST_TEMPLATES}). */
    REPORT_TEMPLATE_LIMIT(HttpStatus.CONFLICT, "Your workspace has reached the limit for report templates"),

    /** A change asked of a template whose file was replaced or read again since the page read it. */
    REPORT_TEMPLATE_STALE(HttpStatus.CONFLICT, "This template changed since you opened it. Reload it to see why"),

    CONFIDENTIAL_REPORT_IN_PROGRESS(HttpStatus.CONFLICT, "A draft of this report is still being made"),

    /** Keep, Create or a pick asked of a report with no draft to review: still drafting, failed, or none at all. */
    CONFIDENTIAL_REPORT_NOT_READY(HttpStatus.CONFLICT, "This report has no draft to review yet"),

    /** A report started in a firm's template that is not published: a draft, being read, or one whose reading failed. */
    CONFIDENTIAL_REPORT_TEMPLATE_UNAVAILABLE(HttpStatus.CONFLICT,
            "That template is not published yet. Pick another, or Standard"),

    /** Create asked of a draft whose template an admin changed since it was written: its parts are laid over it again. */
    CONFIDENTIAL_REPORT_TEMPLATE_CHANGED(HttpStatus.CONFLICT,
            "The template changed since this draft was written. Its parts are updated: check them and create again"),

    /** A firm's template that passed its upload and no longer draws a report: an admin replaces its file. */
    CONFIDENTIAL_REPORT_TEMPLATE_BROKEN(HttpStatus.CONFLICT,
            "This template no longer draws a report: its file needs replacing. Use another template meanwhile"),

    /** Create asked of a draft whose template was deleted since it was started: start it again in another. */
    CONFIDENTIAL_REPORT_TEMPLATE_GONE(HttpStatus.CONFLICT,
            "The template this draft was written for has been deleted. Start a new draft in another template"),

    CONFIDENTIAL_REPORT_NOT_SETTLED(HttpStatus.CONFLICT,
            "Pick a value wherever the sources disagree, and give the candidate a name, before creating the report"),

    CONFIDENTIAL_REPORT_STALE(HttpStatus.CONFLICT, "This draft changed since you opened it. Reload it to see why"),

    /** A created report is a document on file; its draft is edited and created again, never discarded. */
    CONFIDENTIAL_REPORT_ALREADY_CREATED(HttpStatus.CONFLICT, "This report has been created and is in Documents"),

    /** An attached PDF with a password: it cannot be appended untouched. {@code documentId} names which. */
    CONFIDENTIAL_REPORT_ATTACHMENT_PROTECTED(HttpStatus.UNPROCESSABLE_CONTENT,
            "An attached PDF is password-protected, so it can't be added to the report's PDF"),

    /** An attachment over the pages one may add ({@code ReportPdfBinder}). {@code documentId} names which. */
    CONFIDENTIAL_REPORT_ATTACHMENT_TOO_LONG(HttpStatus.UNPROCESSABLE_CONTENT,
            "An attached document has more pages than a report's PDF can carry"),

    /** An attachment that could not be read as the PDF or image it was filed as. {@code documentId} names which. */
    CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE(HttpStatus.UNPROCESSABLE_CONTENT,
            "An attached document could not be read"),

    /** The attachments together are more pages or bytes than one PDF carries. */
    CONFIDENTIAL_REPORT_PDF_TOO_LARGE(HttpStatus.UNPROCESSABLE_CONTENT,
            "With these attachments the report's PDF would be too large"),

    /** Tags are unique per workspace whatever their case. */
    CANDIDATE_TAG_EXISTS(HttpStatus.CONFLICT, "Your team already has that tag"),

    /** A retired tag stays on the people who hold it, but can no longer be put on anyone. */
    CANDIDATE_TAG_RETIRED(HttpStatus.CONFLICT, "That tag is retired. Restore it in Settings to use it again"),

    /** A teammate, or an AI draft, saved this assessment after it was opened here. */
    CANDIDATE_ASSESSMENT_STALE(HttpStatus.CONFLICT,
            "Someone saved this assessment after you opened it. Reload to see their changes"),

    /** The person was saved elsewhere after their Background section was opened here. */
    PERSON_BACKGROUND_STALE(HttpStatus.CONFLICT,
            "This profile changed after you opened it. Reload to see the changes"),

    /** A teammate saved the position's ranking scenario after it was opened here. */
    RANKING_SCENARIO_STALE(HttpStatus.CONFLICT,
            "Someone saved this scenario after you opened it. Reload to see their changes"),

    /** A dashboard that does not exist, is another workspace's, or is someone else's and not shared. */
    DASHBOARD_NOT_FOUND(HttpStatus.NOT_FOUND, "That dashboard does not exist or is not shared with you"),

    /** A teammate's shared dashboard: anyone it is shared with may open it, only the one who made it changes it. */
    DASHBOARD_READ_ONLY(HttpStatus.FORBIDDEN, "Only the person who made this dashboard can change it"),

    /** The dashboard was saved elsewhere after it was opened here. */
    DASHBOARD_STALE(HttpStatus.CONFLICT, "This dashboard was changed since you opened it. Reload to see the changes"),

    /**
     * A start page the member may not open: a dashboard or position that is gone, not theirs, or another workspace's,
     * and the staff pages for a pure client. One answer for all of them, so a guessed id learns nothing.
     */
    START_PAGE_UNAVAILABLE(HttpStatus.UNPROCESSABLE_CONTENT, "That page is not available to you. Choose another"),

    /** A dashboard holds at most thirty charts, so it stays readable and quick to load. */
    DASHBOARD_TOO_MANY_WIDGETS(HttpStatus.BAD_REQUEST, "A dashboard can hold up to 30 charts"),

    /** A library query that does not exist, or not on this kind of dashboard. */
    CHART_QUERY_NOT_FOUND(HttpStatus.NOT_FOUND, "That chart is no longer available"),

    /** A chart type that cannot honestly draw this query's answer: a pie of a median, a line of a breakdown. */
    CHART_TYPE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "That chart type does not fit this data"),

    /** An option the query does not offer, or a value it does not allow. */
    CHART_OPTION_INVALID(HttpStatus.BAD_REQUEST, "That option is not available for this chart"),

    /** One chart of a dashboard's batch failed to answer (a query past its time limit); the rest still draw. */
    CHART_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "That chart could not be answered just now. Try again in a moment"),

    /** The brief's competencies changed after the ranking was opened, so the scenario names the wrong ones. */
    RANKING_BRIEF_CHANGED(HttpStatus.CONFLICT,
            "The brief's competencies changed since you opened this. Reload to see them"),

    /** The AI has nothing to score an executive against until the brief names its competencies. */
    CANDIDATE_ASSESSMENT_NO_CRITERIA(HttpStatus.CONFLICT,
            "The brief has no competencies to assess against yet. Add them in the position's Assessment Criteria step"),

    /** Every score and section is a consultant's: a draft could write nothing, so it is never paid for. */
    CANDIDATE_ASSESSMENT_NOTHING_OPEN(HttpStatus.CONFLICT,
            "Every score and section is already your team's. There is nothing left for the AI to draft"),

    /** What is open the AI has already read, and nothing has been filed since: a draft would say the same again. */
    CANDIDATE_ASSESSMENT_NOTHING_NEW(HttpStatus.CONFLICT,
            "Nothing has been filed since the AI last drafted this assessment. Add a note, log a call or upload a "
                    + "document first"),

    /** Counsel C5 (#1469). */
    ASSESSMENT_UNCONFIRMED_SCORES(HttpStatus.CONFLICT,
            "Keep, change or clear every AI draft before you submit this assessment"),

    /** A teammate decided on the draft first. */
    ASSESSMENT_DRAFT_ALREADY_DECIDED(HttpStatus.CONFLICT,
            "That AI draft has already been confirmed, changed or cleared. Reload to see it"),

    /** The workspace has switched AI-drafted assessments off (#922); a consultant still scores by hand. */
    AI_ASSESSMENT_DISABLED(HttpStatus.CONFLICT,
            "This workspace has turned off AI-drafted assessments. An admin can turn them on in Settings"),

    /** The model answered nothing usable, or could not be reached. Nothing was written or charged. */
    AI_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "The AI could not answer just now. Try again in a moment"),

    /** A stage with live statuses is retired only with them; the last live stage never is. */
    PIPELINE_STAGE_NOT_EMPTY(HttpStatus.CONFLICT, "This stage still has live statuses; retire them with it"),

    /** New people start at a live status in process, so the last of those stays. */
    PIPELINE_STATUS_REQUIRED(HttpStatus.CONFLICT,
            "The pipeline keeps at least one active status for new candidates to start at"),

    PIPELINE_STAGE_REQUIRED(HttpStatus.CONFLICT, "A pipeline keeps at least one stage"),

    /** A stage's default is where a card dropped on it lands, so it is never a way out of the process. */
    PIPELINE_DEFAULT_IN_PROCESS(HttpStatus.CONFLICT, "A stage's default status stays in process"),

    /** Stage labels are unique among stages, a status's label within its stage, whatever their case. */
    PIPELINE_LABEL_TAKEN(HttpStatus.CONFLICT, "That name is already in use"),

    /** Nobody is moved off a status by retiring it: whoever holds it is moved first. */
    PIPELINE_STATUS_HELD(HttpStatus.CONFLICT, "Someone is still on this status. Move them to another before retiring it"),

    /** A retired status stays on whoever holds it, but can no longer be given to anyone. */
    PIPELINE_STATUS_RETIRED(HttpStatus.CONFLICT, "That status is retired. Restore it in Settings to use it again"),

    /** A reorder names every live stage or status exactly once. */
    PIPELINE_ORDER_INVALID(HttpStatus.CONFLICT, "That order does not match the pipeline"),

    /** A reason's name is unique among the workspace's reasons, whatever its case. */
    EXIT_REASON_TAKEN(HttpStatus.CONFLICT, "Your team already has that reason"),

    /** A retired reason stays on whoever was given it, but can no longer be chosen. */
    EXIT_REASON_RETIRED(HttpStatus.CONFLICT, "That reason is retired. Restore it in Settings to use it again"),

    /** A move to a way out that offers reasons names one of them. */
    EXIT_REASON_REQUIRED(HttpStatus.BAD_REQUEST, "Choose why they left"),

    /** A reason that asks for a note (Other) is given with one. */
    EXIT_REASON_NOTE_REQUIRED(HttpStatus.BAD_REQUEST, "Add a note for this reason"),

    /** The reason is not one the candidate's status offers, or they are not out of process at all. */
    EXIT_REASON_NOT_OFFERED(HttpStatus.CONFLICT, "That reason is not offered for this status"),

    /** Changing, reassigning or cancelling a task is its creator's, its assignee's, the lead's or an admin's. */
    TASK_NOT_YOURS(HttpStatus.FORBIDDEN, "Only the person who set this task, whoever holds it, or the lead can change it"),

    /** A task goes, and a mention reaches, only someone who works the position. */
    TASK_ASSIGNEE_NOT_ON_TEAM(HttpStatus.BAD_REQUEST, "That person isn't on this position's team"),

    TASK_PRESET_EXISTS(HttpStatus.CONFLICT, "Your team already has that preset"),

    /** A done or cancelled task is history: it is reopened before it is changed or handed to someone. */
    TASK_CLOSED(HttpStatus.CONFLICT, "Reopen this task to change it"),

    /** A person's owner is a colleague: an active member who is not a client representative. */
    PERSON_OWNER_NOT_STAFF(HttpStatus.BAD_REQUEST, "The owner must be someone on your team"),

    /** Contact lookups are off for a person marked do not contact; nothing was spent. */
    PERSON_DO_NOT_CONTACT(HttpStatus.CONFLICT, "This person is marked do not contact, so contact lookups are off"),

    /**
     * Processing of this person is restricted (GDPR Art. 18): no AI run, contact lookup, email, invite, recording or
     * new position until someone lifts it. Nothing was spent.
     */
    PERSON_PROCESSING_RESTRICTED(HttpStatus.CONFLICT,
            "Processing is restricted for this person, so this can't be done until the restriction is lifted"),
    PERSON_PROCESSING_RESTRICTION_NOT_YOURS(HttpStatus.FORBIDDEN,
            "Only the person who restricted processing, or an admin, can lift it"),
    PERSON_RESEARCH_NEEDS_PROFILE(HttpStatus.UNPROCESSABLE_CONTENT,
            "Add their LinkedIn profile first, so research has a profile to read"),
    /** Asked again before the last refresh had time to land: the paid read is already on its way. */
    PERSON_RESEARCH_REFRESHING(HttpStatus.CONFLICT,
            "Their research is already being refreshed. Give it a few minutes"),

    /**
     * Clearing do not contact on someone who objected while their suppression entries stand (B16): outreach does not
     * read the list, so clearing would reopen contact. An admin removes the entries in Settings first.
     */
    PERSON_OBJECTION_HELD(HttpStatus.CONFLICT,
            "They objected to being contacted. An admin can lift that from the suppression list in Settings"),

    /** A LinkedIn profile or email the workspace's suppression list holds: nobody may file that person again. */
    PERSON_SUPPRESSED(HttpStatus.CONFLICT,
            "This person is on your workspace's suppression list, so they can't be added"),

    /** The firm's legal name, privacy contact and notice link are needed before any privacy notice is sent (#923). */
    CANDIDATE_PRIVACY_NOT_SET_UP(HttpStatus.CONFLICT,
            "An admin needs to fill in your firm's privacy details in Settings → Data & retention first"),
    /** A consent's proof stays while the consent it proves does (#1474). */
    CONSENT_EVIDENCE_IN_USE(HttpStatus.CONFLICT, "This file proves a consent, so it stays while the consent does"),
    /** A note written as an answer's proof stays as written while the answer stands (V280); a correction is a new one. */
    CONSENT_PROOF_LOCKED(HttpStatus.CONFLICT,
            "This note proves a consent answer, so it stays as written. Record a new answer to correct it"),
    PRIVACY_NOTICE_NO_EMAIL(HttpStatus.CONFLICT, "There's no email address on file for this person"),
    PRIVACY_NOTICE_RECENTLY_SENT(HttpStatus.CONFLICT, "This person was sent a privacy notice in the last 14 days"),
    /** The workspace's day of privacy notices is spent; the deployment sets how many. */
    PRIVACY_NOTICE_DAILY_LIMIT(HttpStatus.TOO_MANY_REQUESTS,
            "Your workspace has sent today's privacy notices. Try again tomorrow"),
    /** A privacy page past its date: the page still names the firm to write to, and nothing is recorded. */
    PRIVACY_LINK_EXPIRED(HttpStatus.GONE, "This link has expired"),
    /** The workspace sends privacy notices only; consent requests are an admin's switch (#1267). */
    CONSENT_REQUESTS_OFF(HttpStatus.CONFLICT,
            "Consent requests are off. An admin can turn them on in Settings → Data & retention"),
    CONSENT_ALREADY_GIVEN(HttpStatus.CONFLICT, "This person has already agreed to what you're asking"),
    CONSENT_RECENTLY_REQUESTED(HttpStatus.CONFLICT, "This person was asked for consent in the last 14 days"),
    SHARE_CLIENT_CONFIDENTIAL(HttpStatus.CONFLICT, "This position is confidential, so the email can't name the client"),

    /** An email to the person is on its way to the mail service; erasing them now would race it. Nothing changed. */
    PERSON_ERASE_SEND_IN_FLIGHT(HttpStatus.CONFLICT, "An email to this person is sending right now. Try again in a minute"),
    /**
     * The deployment has no suppression keyset, or none holding the key a workspace's entries were written under.
     * Refused rather than read as an empty list, which would let every suppressed person back in.
     */
    SUPPRESSION_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE,
            "Your workspace's suppression list can't be checked right now, so nobody can be added. Contact Uncava support"),

    /** A whole-workspace export is already being built; its card shows it. Nothing new was started. */
    WORKSPACE_EXPORT_RUNNING(HttpStatus.CONFLICT, "An export is already being built. It will be ready soon"),

    /** Past its expiry, failed or still building: there is no file to download. */
    WORKSPACE_EXPORT_UNAVAILABLE(HttpStatus.NOT_FOUND, "This export is no longer available. Start a new one"),

    /** A platform admin's restore of a workspace that is not deleted, or whose purge has begun. Nothing changed. */
    WORKSPACE_NOT_RESTORABLE(HttpStatus.CONFLICT, "This workspace can't be restored"),

    /** Nothing was saved. Never sent for a stream that ran out of time: see {@link #ASSISTANT_STILL_ANSWERING}. */
    ASSISTANT_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE,
            "The assistant could not answer just now. Try again in a moment"),

    /** Refused before anything is asked or billed. */
    ASSISTANT_BUSY(HttpStatus.SERVICE_UNAVAILABLE,
            "The assistant is busy answering other questions. Try again in a moment"),

    /** The stream closed first; the answer is saved to the chat when ready, so asking again pays twice. */
    ASSISTANT_STILL_ANSWERING(HttpStatus.ACCEPTED,
            "This is taking longer than usual. The answer will appear in this chat when it is ready"),

    /** A conflict rather than a quiet re-run, whose "added 0" would read as a failure. */
    ASSISTANT_PROPOSAL_ALREADY_ACCEPTED(HttpStatus.CONFLICT,
            "This proposal has already been filed"),

    /** A second confirmation of a turn's proposed changes, or one sent while the first is still being made. */
    ASSISTANT_CHANGES_ALREADY_CONFIRMED(HttpStatus.CONFLICT, "These changes have already been confirmed"),

    /**
     * The deployment's switch ({@code ASSISTANT_ENABLED}) is off: nothing is asked, spent or saved. A conflict, not a
     * 503: an operator's deliberate state must not log at ERROR or count toward the 5xx alert.
     */
    ASSISTANT_DISABLED(HttpStatus.CONFLICT,
            "The assistant is turned off for now. Contact Uncava support to turn it back on"),

    /** Nothing is spent: the deployment has no people-search provider configured. */
    EXECUTIVE_SOURCING_UNAVAILABLE(HttpStatus.CONFLICT,
            "Find executives is not set up on this deployment"),

    /** Nothing is written: the caller ticks fewer companies; the cap is on the sourcing config read. */
    EXECUTIVE_SOURCING_TOO_MANY_COMPANIES(HttpStatus.BAD_REQUEST,
            "That is more companies than one run may take"),

    /** One run at a time per mandate, so a second tab cannot double-spend. */
    EXECUTIVE_SOURCING_IN_PROGRESS(HttpStatus.CONFLICT,
            "A Find executives run is already in progress for this mandate"),

    /** No ContactOut key, or it refuses ours: an operator's problem either way, so they read the same. */
    PEOPLE_SEARCH_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE,
            "People search is not available on this deployment"),

    /** CONTACT_LOOKUP_NO_CREDITS' reason: a spent search quota will not refill shortly. */
    PEOPLE_SEARCH_NO_CREDITS(HttpStatus.CONFLICT,
            "People search has no credits left this period"),

    PEOPLE_SEARCH_FAILED(HttpStatus.BAD_GATEWAY,
            "People search did not answer. Try again in a moment"),

    /** ContactOut refused the question itself; the filter's own checks exist so this is never reached. */
    PEOPLE_SEARCH_REJECTED(HttpStatus.BAD_REQUEST,
            "People search could not run that filter. Loosen or change it and try again"),

    /** A search would answer ContactOut's whole index; nothing is spent on it. */
    PEOPLE_SEARCH_EMPTY_FILTER(HttpStatus.BAD_REQUEST,
            "Add at least one filter before searching"),

    /** Only a person a search on this mandate returned can be added from it; nothing is bought to add one. */
    PEOPLE_SEARCH_PERSON_UNKNOWN(HttpStatus.CONFLICT,
            "That person is no longer in the search results. Search again and add them from there"),

    /** No mail service is configured, so no mailbox can be connected or send. */
    MAILBOX_UNAVAILABLE(HttpStatus.CONFLICT, "Outreach email is not set up on this deployment"),

    /** Only the mailbox hosts the deployment lists may be connected. */
    MAILBOX_PROVIDER_UNSUPPORTED(HttpStatus.BAD_REQUEST, "That kind of mailbox cannot be connected"),

    MAILBOX_NOT_CONNECTED(HttpStatus.CONFLICT, "Connect your mailbox first"),

    /** The provider withdrew access (a password change, an admin removing the app); nothing was sent. */
    MAILBOX_RECONNECT_NEEDED(HttpStatus.CONFLICT, "Your mailbox needs reconnecting before it can send"),

    /**
     * The consent screen came back with no matching attempt: too late, already used, or in a browser that
     * never started it. A link handed to someone else ends here and connects nothing.
     */
    MAILBOX_CONNECT_EXPIRED(HttpStatus.BAD_REQUEST, "That connection attempt has expired. Start again"),

    /** The consultant backed out on the provider's screen; the SPA says nothing. */
    MAILBOX_CONNECT_CANCELLED(HttpStatus.BAD_REQUEST, "The mailbox was not connected"),

    MAILBOX_CONNECT_FAILED(HttpStatus.BAD_GATEWAY, "Your mailbox could not be connected. Try again"),

    /**
     * The consent screen came back without the read a reply is noticed by (Google's granular consent lets a box be
     * unticked): connected, a sequence would keep writing to someone who already answered.
     */
    MAILBOX_READ_NOT_GRANTED(HttpStatus.BAD_REQUEST,
            "Allow Uncava to read the replies to its emails on the sign-in screen, then connect again"),

    /** Never retried on our side, so nothing went twice; trying again may still find the first one delivered. */
    MAILBOX_SEND_FAILED(HttpStatus.BAD_GATEWAY, "The email could not be sent. Try again in a moment"),

    /** No Zoom app resolves for the workspace — neither Uncava's nor its own — so Zoom cannot be connected. */
    ZOOM_UNAVAILABLE(HttpStatus.CONFLICT, "Zoom is not set up for your workspace"),

    ZOOM_NOT_CONNECTED(HttpStatus.CONFLICT, "Connect Zoom first"),

    /** Zoom refused the stored token; nothing was made, and only reconnecting helps. */
    ZOOM_RECONNECT_NEEDED(HttpStatus.CONFLICT, "Your Zoom account needs reconnecting"),

    /** The consultant backed out on Zoom's screen; the SPA says nothing. */
    ZOOM_CONNECT_CANCELLED(HttpStatus.BAD_REQUEST, "Zoom was not connected"),

    ZOOM_CONNECT_FAILED(HttpStatus.BAD_GATEWAY, "Zoom could not be connected. Try again"),

    /** A sequence people are on keeps their history: it can be edited, never deleted. */
    OUTREACH_SEQUENCE_IN_USE(HttpStatus.CONFLICT, "People are on this sequence, so it cannot be deleted"),

    /** A run holds only the number of its next step, so a step added or removed would shift it onto another email. */
    OUTREACH_SEQUENCE_STEPS_FIXED(HttpStatus.CONFLICT,
            "People are on this sequence, so steps cannot be added or removed"),

    /**
     * Someone chosen may not be approached — no email, do not contact, out of the running or already in a
     * sequence — and nobody was enrolled. The dialog shows each reason; this is the server holding the line.
     */
    OUTREACH_PERSON_SKIPPED(HttpStatus.CONFLICT, "Someone you chose can no longer be added. Review the list again"),

    /** One live sequence per person per position; a racing start lost to another. */
    OUTREACH_ALREADY_ENROLLED(HttpStatus.CONFLICT, "Someone you chose is already in a sequence on this position"),

    /** The To address must be one the person's contact ledger holds. */
    OUTREACH_ADDRESS_NOT_ON_FILE(HttpStatus.BAD_REQUEST, "That address is not on file for this person"),

    /** Only a sequence still due to send can be stopped; one that ended is already the record. */
    OUTREACH_NOT_RUNNING(HttpStatus.CONFLICT, "This sequence has already ended"),

    /** Nobody marked do not contact is invited to anything. */
    MEETING_DO_NOT_CONTACT(HttpStatus.CONFLICT, "This person is marked do not contact"),

    /** The slot was free when offered and is not now; the dialog offers the times again. */
    MEETING_SLOT_TAKEN(HttpStatus.CONFLICT, "That time is no longer free. Pick another"),

    /** The length, the time or the video link asked for is not one the dialog offers. */
    MEETING_SLOT_INVALID(HttpStatus.BAD_REQUEST, "That time cannot be booked"),

    /** The consultant's calendar could not be read, so no time was offered and no invite was sent. */
    MEETING_CALENDAR_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "Your calendar couldn't be read. Try again"),

    /** Never retried on our side: the calendar may still hold the invite, so the consultant checks before trying again. */
    MEETING_BOOK_FAILED(HttpStatus.BAD_GATEWAY, "The invite could not be sent. Check your calendar before trying again"),

    /** The calendar made the event and sent the invite but answered nothing readable: booking again would invite twice. */
    MEETING_BOOK_UNCONFIRMED(HttpStatus.BAD_GATEWAY,
            "The invite was sent, but your calendar didn't confirm it. Refresh before booking again"),

    /** Only a call booked in Uncava, still to come, is moved or cancelled here; any other is the calendar's own. */
    MEETING_NOT_EDITABLE(HttpStatus.CONFLICT, "This call can only be changed from the calendar it is on"),

    /** The call is on a teammate's calendar, which only they can change. */
    MEETING_NOT_YOURS(HttpStatus.FORBIDDEN, "Only the person whose calendar holds this call can change it"),

    /** The calendar no longer holds the call (deleted or moved there); the drawer reads its meetings again. */
    MEETING_GONE(HttpStatus.CONFLICT, "This call is no longer on your calendar"),

    /** Never retried: the calendar may have sent the update, so the consultant checks before trying again. */
    MEETING_UPDATE_FAILED(HttpStatus.BAD_GATEWAY,
            "The call could not be changed. Check your calendar before trying again"),

    /** No Recall.ai account is configured on this deployment, so no Notetaker is offered. */
    NOTETAKER_NOT_OFFERED(HttpStatus.CONFLICT, "The Notetaker is not set up on this deployment"),

    /** The call has no video link a bot could join. */
    NOTETAKER_NO_JOIN_LINK(HttpStatus.CONFLICT, "This call has no video link for the Notetaker to join"),

    /** A recorder joins a call only for someone whose calendar holds it, or who booked it; never a teammate's call. */
    NOTETAKER_NOT_YOUR_CALL(HttpStatus.FORBIDDEN,
            "Only someone whose calendar holds this call can send the Notetaker"),

    /** The call has already ended. */
    NOTETAKER_MEETING_OVER(HttpStatus.CONFLICT, "This call has already ended"),

    /** A Notetaker is already on its way to this call, sent by this consultant or a teammate. */
    NOTETAKER_ALREADY_SCHEDULED(HttpStatus.CONFLICT, "A Notetaker is already set to record this call"),

    /** Only a recording that is still to come or under way is called back; only a failed one is tried again. */
    NOTETAKER_NOT_CHANGEABLE(HttpStatus.CONFLICT, "This Notetaker can no longer be changed"),

    /** Recall.ai refused or could not be reached; never retried, since a second bot in a call is worse. */
    NOTETAKER_SEND_FAILED(HttpStatus.BAD_GATEWAY, "The Notetaker could not be sent. Try again"),

    /** Recall's pool of bots that join at once was empty (its 507): no bot was made, so asking again is safe. */
    NOTETAKER_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "No Notetaker is free this moment. Try again in half a minute"),

    /** Start now is offered from the start of the call's day, in the consultant's own time zone. */

    /** An earlier call on the same link is still under way: a bot sent now would record it on this person. */
    NOTETAKER_LINK_IN_USE(HttpStatus.CONFLICT, "An earlier call on this link is still under way"),

    /** End & file notes ends a recording; a bot still waiting to be let in is removed instead. */
    NOTETAKER_NOT_RECORDING(HttpStatus.CONFLICT, "The Notetaker is not recording this call"),

    /** Recall would not take the bot out of the call; it is still recording. */
    NOTETAKER_END_FAILED(HttpStatus.BAD_GATEWAY, "The Notetaker could not be stopped. Try again"),

    /** A Recall bot webhook whose signature did not verify, or any delivery while no bot secret is configured. */
    NOTETAKER_WEBHOOK_REJECTED(HttpStatus.UNAUTHORIZED, "Unauthorized"),

    /** Suggest changes reads the transcript, which is kept only as long as the call's note. */
    NOTETAKER_TRANSCRIPT_GONE(HttpStatus.NOT_FOUND, "This call's transcript is no longer kept"),

    /** Suggest changes is offered once the call's notes are filed. */
    NOTETAKER_NOT_READY(HttpStatus.CONFLICT, "The notes from this call are not filed yet"),

    /** Another press on the same call is already reading its transcript; it answers for both. */
    NOTETAKER_SUGGESTIONS_RUNNING(HttpStatus.CONFLICT, "This call's transcript is already being read"),

    /** A suggestion is applied or skipped once; another tab or a teammate decided it first. */
    NOTETAKER_SUGGESTION_DECIDED(HttpStatus.CONFLICT, "This change was already decided"),

    /**
     * The record moved on since the suggestion was made — the tag was retired, the package is held in another
     * currency, or a value applied from the call was edited afterwards — so it can no longer be applied or undone.
     */
    NOTETAKER_SUGGESTION_UNAVAILABLE(HttpStatus.CONFLICT, "This change can no longer be made"),

    /** Another press is already preparing this call's questions; its answer lands for both. */
    INTERVIEW_PLAN_DRAFTING(HttpStatus.CONFLICT, "These questions are already being prepared"),

    /** Recall streams a transcript only to a bot made for it, so the live copilot is chosen before the bot joins. */
    NOTETAKER_COPILOT_LOCKED(HttpStatus.CONFLICT, "Live copilot can only be changed before the Notetaker joins"),

    /** The copilot is read, stopped or steered only on a recording that has one. */
    NOTETAKER_COPILOT_OFF(HttpStatus.CONFLICT, "This call has no live copilot"),

    /** Stopping coaching for everyone is the switcher's, a lead's or an admin's; anyone else closes their own window. */
    NOTETAKER_COPILOT_NOT_YOURS(HttpStatus.FORBIDDEN,
            "Only the person who switched on the copilot, a lead or an admin can stop it"),

    NOTETAKER_COPILOT_SWITCH_NOT_YOURS(HttpStatus.FORBIDDEN,
            "Only the person who sent the Notetaker can change its copilot"),

    /** The call's recording is its sender's alone: the video holds the executive's face and voice. */
    NOTETAKER_RECORDING_NOT_YOURS(HttpStatus.FORBIDDEN, "Only the person who sent the Notetaker can download its recording"),

    /** Recall keeps a recording for a week; past that, or once the bot was discarded, there is nothing to download. */
    NOTETAKER_RECORDING_GONE(HttpStatus.GONE, "This call's recording is no longer kept"),

    NOTETAKER_RECORDING_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "The recording could not be fetched. Try again"),

    /** A sequence uses {{bookingLink}} where the mail service's plan offers no booking pages. */
    OUTREACH_BOOKING_LINK_UNAVAILABLE(HttpStatus.CONFLICT, "Booking links are not set up on this deployment"),

    /** Send now is refused at the day's cap; a scheduled email waits for the next day instead. */
    OUTREACH_DAILY_CAP_REACHED(HttpStatus.CONFLICT, "You have sent today's emails. Schedule this one for tomorrow"),

    OUTREACH_DO_NOT_CONTACT(HttpStatus.CONFLICT, "This person is marked do not contact"),

    /** A reply needs a thread the caller's mailbox started and can still read; a first email needs none. */
    /**
     * An own email holding a variable this executive has no value for and no fallback, or one no email can fill
     * ({@code {{opener}}} included); the body's {@code tokens} names them.
     */
    OUTREACH_TOKENS_UNFILLED(HttpStatus.CONFLICT,
            "Some variables in this email have nothing to fill them. Fill them in, give them a fallback or remove them"),

    OUTREACH_THREAD_UNAVAILABLE(HttpStatus.CONFLICT,
            "There is no email thread from your mailbox to reply in. Send a new email instead"),

    /** Only a scheduled email can be cancelled, and only before the dispatcher has taken it. */
    OUTREACH_MESSAGE_NOT_SCHEDULED(HttpStatus.CONFLICT, "This email is no longer waiting to be sent"),

    /** More files than one email may carry ({@code lightmove.outreach.attachments.max-files}). */
    OUTREACH_TOO_MANY_ATTACHMENTS(HttpStatus.BAD_REQUEST, "That's more files than one email can carry"),

    /** An email's files together past {@code lightmove.outreach.attachments.max-total-bytes}. */
    OUTREACH_ATTACHMENTS_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "These files are too large to send together"),

    /** It goes from its sender's own mailbox, so only they may take it back. */
    OUTREACH_MESSAGE_NOT_YOURS(HttpStatus.FORBIDDEN, "Only the person who wrote this email can cancel it"),

    /** The booking page behind the link could not be made; nothing was started or sent. */
    OUTREACH_BOOKING_LINK_FAILED(HttpStatus.BAD_GATEWAY, "Your booking page couldn't be set up. Try again"),

    /** No credential encryption key is configured, so a workspace's own app keys cannot be stored or read. */
    INTEGRATION_ENCRYPTION_UNAVAILABLE(HttpStatus.CONFLICT,
            "Your own app's keys cannot be stored on this deployment. Use the shared app"),

    /** An approval for Uncava's shared app on a deployment that offers none at that provider. */
    INTEGRATION_SHARED_APP_UNAVAILABLE(HttpStatus.CONFLICT, "Uncava's shared app is not offered on this deployment"),

    /** The provider refused an own app's keys when asked before saving them; {@code providerError} is its code. */
    INTEGRATION_KEYS_REFUSED(HttpStatus.UNPROCESSABLE_CONTENT, "The provider refused these keys. Nothing was saved"),

    /** The provider gave no answer about an own app's keys, or none about the keys, so nothing was saved or recorded. */
    INTEGRATION_PROVIDER_UNREACHABLE(HttpStatus.BAD_GATEWAY,
            "We couldn't get an answer from the provider about these keys. Try again in a moment"),

    /** A webhook delivery whose signature did not verify, or one this deployment is not set up to read. */
    MAILBOX_WEBHOOK_REJECTED(HttpStatus.UNAUTHORIZED, "Unauthorized"),

    /** A key id that is not in the caller's workspace, or not one the caller may see. */
    API_KEY_NOT_FOUND(HttpStatus.NOT_FOUND, "That API key does not exist"),

    /** The caller already holds {@code lightmove.public-api.max-active-keys-per-user} live personal keys. */
    API_KEY_LIMIT_REACHED(HttpStatus.CONFLICT, "You have the most API keys allowed. Revoke one you no longer use"),

    /** A key asking for {@code mcp:use} alone, which would reach the MCP server and read nothing there. */
    API_KEY_READS_NOTHING(HttpStatus.BAD_REQUEST, "Choose what the key may read besides MCP access"),

    /** Every refusal of a public API key — missing, malformed, unknown, revoked, expired or its owner's access gone — alike. */
    API_KEY_INVALID(HttpStatus.UNAUTHORIZED, "The API key is missing, invalid or no longer active"),

    MCP_CREDENTIAL_INVALID(HttpStatus.UNAUTHORIZED,
            "The access token or API key is missing, invalid or no longer active"),

    /** An OAuth token calling an MCP tool it lacks a scope for; {@code WWW-Authenticate} names the scopes to ask for. */
    MCP_SCOPE_INSUFFICIENT(HttpStatus.FORBIDDEN, "This connection was not granted the access this tool needs"),

    /** A live key asking a route outside its scopes; the body names the scope as {@code requiredScope}. */
    API_KEY_SCOPE_MISSING(HttpStatus.FORBIDDEN, "This API key does not carry the scope this request needs"),

    /** A workspace key changing something only a person changes, such as a task, without naming who it acts for. */
    API_KEY_ON_BEHALF_OF_REQUIRED(HttpStatus.BAD_REQUEST,
            "A workspace key changes this only for a member: send Uncava-On-Behalf-Of with their user id"),

    /** {@code Uncava-On-Behalf-Of} from a personal key, or naming no active staff member of the key's workspace. */
    API_KEY_ON_BEHALF_OF_INVALID(HttpStatus.BAD_REQUEST,
            "Uncava-On-Behalf-Of must name an active staff member of this workspace, and only a workspace key may send it"),

    /** A write through a key or an AI app in a workspace whose admin has not allowed that door to write. */
    /** A workspace holds as many webhook endpoints as it may. */
    WEBHOOK_ENDPOINT_LIMIT_REACHED(HttpStatus.CONFLICT,
            "This workspace already has as many webhook endpoints as it may. Delete one first"),

    /** No credential encryption key is configured, so no webhook's signing secret can be stored. */
    WEBHOOK_SIGNING_UNAVAILABLE(HttpStatus.CONFLICT, "Webhooks cannot be signed on this deployment"),

    EXTERNAL_WRITES_DISABLED(HttpStatus.FORBIDDEN,
            "This workspace does not allow changes through this connection. An admin of the workspace can allow them"),

    /** A destructive public route called without {@code If-Match}: a removal must name the version it saw. */
    PRECONDITION_REQUIRED(HttpStatus.PRECONDITION_REQUIRED,
            "Send If-Match with the ETag you read, so nothing changed since is removed"),

    /** An {@code Idempotency-Key} whose first request is still running: retry once it has answered. */
    IDEMPOTENCY_IN_PROGRESS(HttpStatus.CONFLICT,
            "A request with this Idempotency-Key is still running. Retry once it has answered"),

    /** An {@code Idempotency-Key} already used for a different request by the same credential. */
    IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_CONTENT,
            "This Idempotency-Key was already used for a different request. Use a new key for a new request"),

    /** An {@code Idempotency-Key} that is blank, longer than 255 characters, or not printable ASCII. */
    IDEMPOTENCY_KEY_INVALID(HttpStatus.BAD_REQUEST,
            "An Idempotency-Key is 1 to 255 printable characters, such as a UUID"),

    /** An {@code If-Match} naming a version the row has moved past. */
    PRECONDITION_FAILED(HttpStatus.PRECONDITION_FAILED,
            "This record changed since you read it. Read it again and retry"),

    /** A universe read past {@code lightmove.export.*}: refused, never truncated, as the export is. */
    PUBLIC_API_UNIVERSE_TOO_LARGE(HttpStatus.BAD_REQUEST,
            "This stage is too large to read in one call. Page through the companies and candidates routes instead"),

    /** A grant id that is not in the caller's workspace, or not one the caller may see. */
    OAUTH_GRANT_NOT_FOUND(HttpStatus.NOT_FOUND, "That connection does not exist"),

    /** A client id or redirect the authorization server does not know, asked for on the consent screen. */
    OAUTH_CLIENT_NOT_FOUND(HttpStatus.NOT_FOUND, "That app is not registered with Uncava"),

    /** A consent read for an authorization request that is not the caller's, has ended, or never existed. */
    OAUTH_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "That connection request has expired. Start again from the app"),

    /** A paid action the workspace's credits cannot cover; the body carries {@code required}, {@code available} and {@code resetsAt}. */
    INSUFFICIENT_CREDITS(HttpStatus.PAYMENT_REQUIRED, "Your workspace is out of contact credits"),

    /** Search or AI past the workspace's monthly fair-use ceiling; the body carries {@code kind} and {@code resetsAt}. */
    FAIR_USE_REACHED(HttpStatus.TOO_MANY_REQUESTS,
            "Your workspace has reached this month's fair-use limit for this feature"),

    /** A paid action after the workspace's trial ended with no plan bought; the body carries {@code trialEndedAt}. */
    TRIAL_ENDED(HttpStatus.PAYMENT_REQUIRED, "Your workspace's trial has ended. Choose a plan to carry on"),

    CREDIT_HOLD_NOT_FOUND(HttpStatus.NOT_FOUND, "That credit hold does not exist"),

    /** A capture of a released hold, or a release or refund of one already settled the other way. */
    CREDIT_HOLD_SETTLED(HttpStatus.CONFLICT, "That credit hold has already been settled"),

    /** An idempotency key already naming a different action, or a charge replaying a hold never captured. */
    CREDIT_IDEMPOTENCY_KEY_REUSED(HttpStatus.CONFLICT, "That request key was already used for another charge"),

    /** A platform edit to a subscription Stripe bills: Stripe's webhooks own its plan and seats. */
    SUBSCRIPTION_BILLED_BY_STRIPE(HttpStatus.CONFLICT, "This workspace pays through Stripe, so its plan is changed there"),

    /** Checkout or the portal on a deployment without Stripe, or Stripe refusing the request. */
    BILLING_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Paying online is not available right now"),

    /** A plan with no Stripe price for the interval asked, Enterprise included: its price is agreed, not bought. */
    BILLING_PLAN_UNKNOWN(HttpStatus.BAD_REQUEST, "That plan cannot be bought online"),

    BILLING_PACK_UNKNOWN(HttpStatus.BAD_REQUEST, "That credit pack does not exist"),

    /** Staff past an invoiced workspace's agreed seats; the body carries {@code seats}. */
    SEAT_LIMIT_REACHED(HttpStatus.CONFLICT, "Every seat your workspace pays for is taken. Ask Uncava to add seats"),

    /** A Stripe webhook whose signature does not verify, or any delivery while no webhook secret is configured. */
    BILLING_WEBHOOK_REJECTED(HttpStatus.BAD_REQUEST, "Bad Request"),

    /** A photo that is not a JPEG or PNG this server can read, or claims a raster too large to decode. */
    EMAIL_IMAGE_UNREADABLE(HttpStatus.BAD_REQUEST, "That picture could not be read. Use a JPEG or PNG"),

    EMAIL_IMAGE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "That picture is too large. Use one under 5 MB"),

    /** Another person's signature reads the same as one that never existed. */
    EMAIL_SIGNATURE_NOT_FOUND(HttpStatus.NOT_FOUND, "That signature does not exist"),

    EMAIL_SIGNATURE_LIMIT_REACHED(HttpStatus.CONFLICT, "You can keep up to 10 signatures"),

    /** Another person's personal email template reads the same as one that never existed. */
    EMAIL_TEMPLATE_NOT_FOUND(HttpStatus.NOT_FOUND, "That email template does not exist"),

    /** A shared email template changed by someone who is neither its owner nor a workspace admin. */
    EMAIL_TEMPLATE_NOT_YOURS(HttpStatus.FORBIDDEN,
            "Only its owner or a workspace admin can change this template. Duplicate it to make your own"),

    EMAIL_TEMPLATE_LIMIT_REACHED(HttpStatus.CONFLICT, "You can keep up to 100 email templates"),

    /** The version sent is not the row's: someone saved or shared the template since it was read. */
    EMAIL_TEMPLATE_STALE(HttpStatus.CONFLICT,
            "Someone changed this template after you opened it. Reload to see their version"),

    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong on our end");

    private final HttpStatus status;
    private final String defaultMessage;
}
