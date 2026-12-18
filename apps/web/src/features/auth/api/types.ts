/**
 * The API's contract, mirrored.
 *
 * Kept by hand rather than generated, because there are a dozen types and a codegen step would be
 * more machinery than it saves. If this list grows past the auth module, generate it from the
 * OpenAPI document instead of maintaining it twice.
 */

import type { StartPage } from "../../startpage/api/types";
import type { DateFormatStyle, DateTimePreferences, TimeFormatStyle } from "../../../lib/datetime";

export type WorkspaceRole = "ADMIN" | "MEMBER" | "CLIENT";

/**
 * Mirrors the API's `WorkspaceMode`: who the workspace hires for — client companies, or its own business
 * units. The one list of the modes; the type, the form's schema and the choice cards all derive from it.
 */
export const WORKSPACE_MODES = ["AGENCY", "COMPANY"] as const;
export type WorkspaceMode = (typeof WORKSPACE_MODES)[number];

/** Mirrors the API's `PlatformAction`: what a user may do outside any workspace. */
export type PlatformAction =
  | "TEMPLATE_LIBRARY_MANAGE"
  | "CREDIT_GRANT"
  | "SUBSCRIPTION_MANAGE"
  | "WORKSPACE_LIFECYCLE_MANAGE"
  | "PROMPT_MANAGE"
  | "PROMPT_PROMOTE"
  | "EVAL_RUN"
  | "PLATFORM_SETTINGS_MANAGE"
  | "SUBPROCESSOR_NOTICE_MANAGE"
  | "MIGRATION_MANAGE"
  | "WORDING_MANAGE"
  | "WORDING_PUBLISH";

export interface WorkspaceSummary {
  id: string;
  name: string;
  slug: string;
  logoMark: string | null;
  mode: WorkspaceMode;
  /** Null for a pure client: it describes the firm's own people, and a portal guest is not one. */
  emailDomain: string | null;
  /** The caller's workspace roles — a set. Admin checks read `roles.includes("ADMIN")`. */
  roles: WorkspaceRole[];
  /** When this membership became active. Settings → Profile reads it as "joined Mar 2026". */
  joinedAt: string | null;
  /** The universe company the firm was picked as at signup; null for one typed in by hand. */
  company: WorkspaceCompany | null;
}

export interface WorkspaceCompany {
  apolloAccountId: string;
  industry: string | null;
  city: string | null;
  country: string | null;
  website: string | null;
  linkedinUrl: string | null;
  logoUrl: string | null;
}

/** The Data Processing Agreement an admin is asked to accept for the session's workspace (#1332). */
export interface DpaUpdate {
  version: string;
  url: string;
}


/** Language codes: the one the person reads in, their own choice (null follows the workspace) and the workspace's. */
export interface UserLanguage {
  effective: string;
  own: string | null;
  workspace: string;
}

export interface User {
  id: string;
  email: string;
  fullName: string;
  title: string | null;
  /** The stored photo's link (`/api/v1/avatars/…`), or null for initials. */
  avatarUrl: string | null;
  /** False where the workspace's identity provider supplies the photo: Settings → Profile offers no change. */
  avatarEditable: boolean;
  /** Shown in the person's email signature; null when they gave none. */
  phone: string | null;
  /** Their own LinkedIn profile, canonical `https://www.linkedin.com/in/<slug>`. */
  linkedinUrl: string | null;
  emailVerified: boolean;

  /**
   * False for a provider-only sign-in. Settings → Security offers the reset flow instead of a
   * current-password box that could never be filled.
   */
  hasPassword: boolean;

  /** IANA zone id every date reads in: the user's own choice, else the workspace's (`dateTime.effective`). */
  timezone: string;

  /** The zone and formats every date reads in, and the own and workspace choices they are settled from. */
  dateTime: UserDateTime;
  /** The language the person reads in, and the own and workspace choices it is settled from. */
  language: UserLanguage;

  /**
   * The workspace this session is in — the access token's tenant claim. Null until the user has
   * created a workspace or accepted an invitation. The router reads this to decide whether someone
   * belongs in the app or back in the onboarding wizard.
   */
  workspace: WorkspaceSummary | null;

  /** Where Uncava opens in that workspace (Home when nothing is saved); null with no workspace. */
  startPage: StartPage | null;

  /** Every workspace the user is an active member of, oldest first. What the switcher lists. */
  workspaces: WorkspaceSummary[];

  /**
   * The redeemable invitations addressed to this user, to workspaces they are not yet in. Server-derived
   * so an invitee is routed to "join {workspace}" from any tab — the emailed token lives in one tab's
   * sessionStorage, but this survives everywhere the session does — and so someone already placed sees
   * an invitation to a second workspace without opening the email.
   */
  pendingInvitations: PendingInvitation[];

  /** The terms and privacy policy changed since this person last accepted them: every screen waits for the tick. */
  termsUpdateRequired: boolean;
  /** The version in force, sent back with the tick so it names what was read. */
  termsVersion: string;
  /**
   * The Data Processing Agreement the session's workspace has not accepted (#1332), for a caller who may accept it for
   * the firm; null for everyone else and while Uncava names none.
   */
  dpaUpdate?: DpaUpdate | null;

  /**
   * Empty for everyone but LightMove staff. Shows the Platform settings group and nothing more — the
   * server re-reads the grant on every platform call.
   */
  platformActions: PlatformAction[];
}

/** What the invitee is told about an outstanding invitation. Deliberately token-free: the id redeems it. */
export interface PendingInvitation {
  id: string;
  /** May be the workspace the session is in: a client contact invited as staff, or staff named a contact. */
  workspaceId: string;
  workspaceName: string;
  role: WorkspaceRole;
  inviterName: string | null;
}

export interface AuthResponse {
  /** Held in memory only. Never localStorage — see AuthProvider. */
  accessToken: string;
  /** Seconds. Lets the client refresh *before* a 401 rather than in response to one. */
  expiresIn: number;
  user: User;
}

/**
 * A right password, or emailed link, from a person with two-factor authentication on: no session yet. The challenge
 * itself is an httpOnly cookie the browser holds, so nothing here is a credential.
 */
export interface MfaChallenge {
  mfaRequired: true;
  /** Seconds the code may still be typed in before signing in starts again. */
  expiresIn: number;
}

/** What login, a reset link and a verification link answer. */
export type SignInAnswer = AuthResponse | MfaChallenge;

export function isMfaChallenge(answer: SignInAnswer | User): answer is MfaChallenge {
  return "mfaRequired" in answer && answer.mfaRequired === true;
}

/** A workspace the person is in, by name. */
export interface AccountWorkspace {
  id: string;
  name: string;
}

/** A live position the person is the only lead of, so it is handed over before their account can go. */
export interface HandoverPosition {
  workspaceId: string;
  workspaceName: string;
  projectId: string;
  title: string;
}

/** What deleting the caller's account would do, and what it asks of them first. */
export interface AccountDeletionPreview {
  /** Every workspace they would leave. */
  workspaces: AccountWorkspace[];
  soleAdminOf: AccountWorkspace[];
  soleLeadOf: HandoverPosition[];
  /** A password account gives its password; one with none must have signed in moments ago. */
  proof: "PASSWORD" | "RECENT_SIGN_IN";
  /** A password account with two-factor on gives a code as well. */
  codeRequired: boolean;
  signedInRecently: boolean;
  /** Lower-cased provider ids the account signs in with, to sign in again with. */
  signInProviders: string[];
}

export interface DeleteAccountRequest {
  currentPassword?: string;
  code?: string;
}

/** Settings → Security's two-factor card. Never the secret or a code: those are shown once. */
export interface MfaStatus {
  /** Whether it may be turned on here; someone who has it may always turn it off. */
  offered: boolean;
  enabled: boolean;
  enabledAt: string | null;
  recoveryCodesLeft: number;
}

/** The secret, once, for the QR code drawn from `otpauthUri` or typed in as a setup key. */
export interface MfaSetup {
  secret: string;
  otpauthUri: string;
}

/**
 * Turning two-factor on or off, or new recovery codes: the current password, where the account has one, and a code. An
 * account with no password sends the code alone.
 */
export interface MfaChangeRequest {
  currentPassword?: string;
  code: string;
}

export interface SignupRequest {
  fullName: string;
  email: string;
  password: string;
  termsAccepted: boolean;
}

export interface LoginRequest {
  email: string;
  password: string;
}

/**
 * Settings → Profile. No email and no role: the address is the identity, and authority is granted by
 * an admin — neither is the holder's to change here.
 */
export interface UpdateProfileRequest {
  fullName: string;
  title: string | null;
  /** Null is Automatic (the device's zone); a null format keeps the workspace's. */
  timezone: string | null;
  dateFormat: DateFormatStyle | null;
  timeFormat: TimeFormatStyle | null;
  /** A language code; null follows the workspace's. */
  language: string | null;
  /** Left out: unchanged. Blank: cleared. */
  phone?: string;
  linkedinUrl?: string;
}

/** Settings → Security. The confirm field never leaves the client — two matching copies prove nothing. */
export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

/** Mirrors the API's `DeviceKind`. Widen both together — an unmirrored member renders a blank icon. */
export type DeviceKind = "DESKTOP" | "MOBILE" | "TABLET" | "EXTENSION" | "UNKNOWN";

/** One signed-in device in Settings → Active sessions. */
export interface ActiveSession {
  /** The refresh-token family id — stable across the rotations happening under a live session. */
  id: string;
  /** "macOS — Safari", or "Unknown device" for a User-Agent we do not recognise. */
  device: string;
  deviceKind: DeviceKind;
  /** Shown in place of a city: an address the owner does not recognise is the signal that matters. */
  ipAddress: string | null;
  lastActiveAt: string;
  current: boolean;
}

export interface CreateWorkspaceRequest {
  name: string;
  mode: WorkspaceMode;
  /** The universe company picked; null for a firm typed in by hand. The server files it under its own name. */
  apolloAccountId: string | null;
  /** The data processing agreement's tick, sent only while founding; editing the step never asks again. */
  dpaAccepted?: boolean;
}

/** What founding a workspace asks the founder to accept (#928); both null where the deployment names no agreement. */
export interface WorkspaceLegal {
  dpaVersion: string | null;
  dpaUrl: string | null;
}

/** A first provider sign-in waiting on the terms tick: the provider's details, shown before any account exists. */
export interface PendingRegistration {
  /** The registration id, lower-case, for the button's mark. */
  provider: string;
  email: string;
  fullName: string;
}

export interface InviteRequest {
  email: string;
  role: WorkspaceRole;
}

/** What an invitation link says, readable before the invitee has an account. */
export interface InvitationPreview {
  email: string;
  role: WorkspaceRole;
  workspaceName: string;
  inviterName: string | null;
  /** When the link stops working: the server's own lifetime, never a number the page assumes. */
  expiresAt: string;
}

/** Which sign-in methods this deployment actually offers. */
export interface AuthProviders {
  /**
   * The OAuth registration ids this deployment has configured — "google", "linkedin", … Ids rather
   * than flags, because that is what keeps adding a provider a server-side config change: the id is
   * both the button and its authorisation path.
   */
  providers: string[];
}

/**
 * An RFC 9457 ProblemDetail, as GlobalExceptionHandler produces it.
 *
 * `code` is the stable machine-readable identity of the failure — switch on that, never on `detail`,
 * whose wording is free to change.
 */
export interface ApiError {
  code: string;
  detail: string;
  status: number;
  correlationId: string;
  /** Present on a validation failure: field name → the message to show beneath it. */
  fieldErrors?: Record<string, string>;
  /** Present on CANDIDATE_POSSIBLE_DUPLICATE: the workspace people of that name at that employer. */
  personIds?: string[];
  /** Present on PERSON_DOCUMENT_DUPLICATE: the file already holding the same bytes. */
  duplicateOf?: { documentId: string; versionNo: number };
  /** Present on a confidential report's attachment refusals: the document that would not go into the PDF. */
  documentId?: string;
  /** Present on REPORT_TEMPLATE_TAGS_UNKNOWN: the template's tags Uncava does not fill. */
  tags?: string[];
  /** Present on INSUFFICIENT_CREDITS: what the find costs and what the workspace has. */
  required?: number;
  available?: number;
  /** Present on INSUFFICIENT_CREDITS and FAIR_USE_REACHED: when the month's allowance starts again. */
  resetsAt?: string;
  /** Present on FAIR_USE_REACHED: which use reached its ceiling. */
  kind?: string;
  /** Present on TRIAL_ENDED: when the workspace's trial ended. */
  trialEndedAt?: string;
  /** Present on CLIENT_ALREADY_EXISTS: the live record holding that name or company, to file under instead. */
  clientId?: string;
  /** Present on INTEGRATION_KEYS_REFUSED: the provider's own code, such as `AADSTS7000215` or `invalid_client`. */
  providerError?: string;
  /** Present on ACCOUNT_HANDOVER_REQUIRED: the workspaces the person is the only admin of. */
  soleAdminOf?: AccountWorkspace[];
  /** Present on ACCOUNT_HANDOVER_REQUIRED: the live positions the person is the only lead of. */
  soleLeadOf?: HandoverPosition[];
}

/** A zone and two formats; on `own` each is null where the person keeps the workspace's. */
export interface DateTimeChoice {
  timeZone: string | null;
  dateFormat: DateFormatStyle | null;
  timeFormat: TimeFormatStyle | null;
}

export interface UserDateTime {
  effective: DateTimePreferences;
  /** A null zone is Automatic: it follows this person's device. A null format is the workspace's. */
  own: DateTimeChoice;
  /** The zone this person's browser last reported; null until one has. */
  deviceTimeZone: string | null;
  /** Null outside a workspace. */
  workspace: DateTimePreferences | null;
}
