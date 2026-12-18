package app.lightmove.api.core.security.dto;

import app.lightmove.api.core.security.rbac.PlatformAction;
import app.lightmove.api.workspace.dto.WorkspaceSummary;
import java.util.List;
import java.util.UUID;

/** The current user, as {@code /auth/me} and every auth response return them. */
public record UserResponse(
        UUID id,
        String email,
        String fullName,
        String title,
        String avatarUrl,

        /** Whether Settings → Profile offers Change and Remove photo; false once an identity provider supplies it. */
        boolean avatarEditable,

        /** Shown in the person's email signature; null when they gave none. */
        String phone,
        String linkedinUrl,
        boolean emailVerified,

        /**
         * Whether this account has a local password at all. False for a provider-only sign-in, which is
         * what lets Settings → Security offer the reset flow instead of a current-password box that can
         * never be filled. Disclosed only to the account's owner.
         */
        boolean hasPassword,

        /** IANA zone id the app formats dates in: the user's own, else the workspace's ({@link #dateTime}'s effective). */
        String timezone,

        /** The time zone and formats every date reads in, and the own and workspace choices they are settled from. */
        UserDateTimeResponse dateTime,

        /** The language the person reads in, and the own and workspace choices it is settled from. */
        UserLanguageResponse language,

        /** The session's workspace — the token's {@code wsId} — or null; the frontend routes on it. */
        WorkspaceSummary workspace,

        /** Where Uncava opens in that workspace; null with no workspace. */
        StartPageResponse startPage,

        /** Every active membership, oldest first — what the switcher lists. */
        List<WorkspaceSummary> workspaces,

        /**
         * Redeemable invitations to workspaces the user is not yet in. Server-derived so an invitee is
         * routed to "join {workspace}" from any tab, not only the one holding the emailed token.
         */
        List<PendingInvitationSummary> pendingInvitations,

        /** What the user may do outside any workspace — empty for everyone but LightMove staff. */
        List<PlatformAction> platformActions,

        /** The terms and privacy policy changed since this person last accepted them: every screen waits for the tick. */
        boolean termsUpdateRequired,

        /** The version in force, which the re-acceptance sheet sends back so a tick names what was read. */
        String termsVersion,

        /**
         * The agreement the session's workspace still owes, for a caller holding {@code WORKSPACE_MANAGE} there (#1332);
         * null for everyone else, and while the deployment names no agreement.
         */
        DpaUpdateResponse dpaUpdate
) {}
