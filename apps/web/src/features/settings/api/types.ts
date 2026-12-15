import type { OAuthClientKind } from "../../oauth/api/types";

/** Settings → Integrations' contract, hand-mirrored from the API like the other modules'. */

export type IntegrationProvider = "GOOGLE" | "MICROSOFT" | "ZOOM";

/** Whose OAuth app a provider is connected through: Uncava's shared one, or the workspace's own. */
export type CredentialMode = "SHARED" | "OWN";

/** One provider. The client secret is write-only: `secretSet` says one is held, and only its last four come back. */
export interface WorkspaceIntegration {
  provider: IntegrationProvider;
  mode: CredentialMode;
  clientId: string | null;
  tenantId: string | null;
  /** yyyy-MM-dd, as read off the provider's console. */
  secretExpiresOn: string | null;
  secretSet: boolean;
  /** The held secret's last four characters; null when none is held. */
  secretHint: string | null;
  /** When the held secret was saved, and by whom; null for one saved before either was recorded. */
  secretSavedAt: string | null;
  secretSavedBy: string | null;
  /** When the provider last checked the keys; null when it never has. */
  keysCheckedAt: string | null;
  /** The provider's code when that check, or a mailbox's refresh, was refused; null when accepted or never checked. */
  keysRefusedWith: string | null;
  sharedOffered: boolean;
  redirectUri: string;
  scopes: string[];
  /** Microsoft's one-time approval link for Uncava's app; null elsewhere. */
  adminConsentUrl: string | null;
  ownAppGuideUrl: string | null;
  sharedAppGuideUrl: string | null;
  updatedAt: string | null;
  /** When an admin came back from Microsoft's admin-consent link having approved Uncava's app; Microsoft only. */
  adminConsentedAt: string | null;
  adminConsentTenantId: string | null;
  /** Live mailboxes (Zoom accounts, for Zoom) connected through the app in use; each connects again on a change of app. */
  connectionsThroughApp: number;
}

export interface WorkspaceIntegrations {
  providers: WorkspaceIntegration[];
  /** False where the deployment has no key to encrypt a workspace's own secret with. */
  ownAppsOffered: boolean;
  /** False where the deployment has no Recall account, so calendars are read directly. */
  recallOffered: boolean;
}

/** On `OWN` the provider is asked before anything is saved; a blank `clientSecret` keeps the one held for the same client ID. */
export interface UpdateIntegrationRequest {
  mode: CredentialMode;
  clientId?: string;
  clientSecret?: string;
  tenantId?: string;
  secretExpiresOn?: string | null;
}

/** Settings → API keys. A key is `PERSONAL` (its owner's reach) or `SERVICE` (the whole workspace's). */
export type ApiKeyKind = "PERSONAL" | "SERVICE";

/** As of the read; "expires soon" is the screen's own reading of `expiresAt`. */
export type ApiKeyStatus = "ACTIVE" | "EXPIRED" | "REVOKED";

export type ApiKeyScope =
  | "projects:read"
  | "companies:read"
  | "candidates:read"
  | "candidates.contacts:read"
  | "candidates.compensation:read"
  | "candidates.demographics:read"
  | "tasks:read"
  | "documents:read"
  | "notes:read"
  | "people:read"
  | "projects:write"
  | "companies:write"
  | "candidates:write"
  | "tasks:write"
  | "documents:write"
  | "notes:write"
  | "people:write"
  | "webhooks:subscribe"
  | "mcp:use";

/** Never the secret: `tokenHint` is its first and last characters, which cannot be used. */
export interface ApiKey {
  id: string;
  name: string;
  kind: ApiKeyKind;
  status: ApiKeyStatus;
  tokenHint: string;
  scopes: ApiKeyScope[];
  /** Null on a workspace key. */
  ownerUserId: string | null;
  ownerName: string | null;
  createdByName: string | null;
  createdAt: string;
  expiresAt: string;
  lastUsedAt: string | null;
  lastUsedIp: string | null;
  revokedAt: string | null;
  revokedByName: string | null;
  revokedReason: string | null;
}

export interface CreateApiKeyRequest {
  name: string;
  kind: ApiKeyKind;
  scopes: ApiKeyScope[];
  expiresInDays: number;
}

/** The one answer that carries the secret; nothing returns it again. */
export interface CreatedApiKey {
  key: ApiKey;
  secret: string;
}

/** An AI app connected over MCP: one person, one workspace, the scopes they ticked. Carries no token. */
export interface OAuthGrant {
  id: string;
  clientId: string;
  clientName: string;
  clientKind: OAuthClientKind;
  /** For a metadata document, the host it was read from. */
  clientHost: string | null;
  verified: boolean;
  /** Where the app sends the browser back to — what the consent screen named. */
  redirectHost: string | null;
  logoUri: string | null;
  scopes: ApiKeyScope[];
  ownerUserId: string;
  /** Always someone: a grant ends with its owner's membership. */
  ownerName: string;
  connectedAt: string;
  lastUsedAt: string | null;
  expiresAt: string | null;
}

/** Settings → Security → Audit log's Category filter, as the API spells it. */
export type AuditLogGroup =
  | "signIn"
  | "membersAndAccess"
  | "exportsAndDownloads"
  | "dataRequests"
  | "settings"
  | "apiKeysAndAiApps"
  | "outreach";

export type AuditActorKind = "MEMBER" | "UNCAVA" | "API_KEY" | "SYSTEM";

/** One audit log line, phrased by the server from an allowlist; no event's own payload ever reaches the client. */
export interface AuditLogEntry {
  id: number;
  occurredAt: string;
  type: string;
  group: AuditLogGroup | null;
  outcome: "SUCCESS" | "FAILURE";
  actorKind: AuditActorKind;
  actorUserId: string | null;
  actorName: string | null;
  actorAvatarUrl: string | null;
  actorRemoved: boolean;
  summary: string;
  positionTitle: string | null;
  ipAddress: string | null;
}

export interface AuditLogPage {
  entries: AuditLogEntry[];
  /** Passed back as `before`; null on the last page. */
  nextCursor: number | null;
}

/** Someone the Person filter offers — everyone the workspace ever held, removed members included. */
export interface AuditLogPerson {
  userId: string;
  name: string | null;
  avatarUrl: string | null;
  removed: boolean;
}
