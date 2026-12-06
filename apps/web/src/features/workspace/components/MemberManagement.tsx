import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, Select, useToast } from "../../../components/ui";
import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import { titleCase } from "../../../lib/format";
import { useAuth } from "../../auth/AuthProvider";
import type { WorkspaceRole } from "../../auth/api/types";
import { INVITE_ROLES } from "../../auth/schemas";
import { PROJECTS_KEY } from "../../projects/api/projectsApi";
import * as workspaceApi from "../api/workspaceApi";
import type { Invitation, Member } from "../api/types";
import { workspaceWording } from "../wording";

/** Reloads what a roster change touches: yourself first when it was you, since your token's claims moved. */
function useRosterRefresh(member: Member) {
  const { user, reload } = useAuth();
  const queryClient = useQueryClient();
  const isSelf = member.userId === user?.id;
  const refresh = async () => {
    if (isSelf) await reload();
    void queryClient.invalidateQueries({ queryKey: workspaceApi.MEMBERS_KEY });
    void queryClient.invalidateQueries({ queryKey: PROJECTS_KEY });
  };
  return { isSelf, refresh };
}

/**
 * An admin's role picker on one roster row. The workspace tier has two staff roles, so it stays a single select;
 * the API takes the staff roles, and keeps a client-contact role the member also holds.
 */
export function MemberRoleSelect({ member }: { member: Member }) {
  const toast = useToast();
  const { isSelf, refresh } = useRosterRefresh(member);
  const [confirmDemote, setConfirmDemote] = useState(false);
  const { data: roster = [] } = useQuery({ queryKey: workspaceApi.MEMBERS_KEY, queryFn: workspaceApi.members });
  const isLastAdmin = roster.filter((other) => other.roles.includes("ADMIN")).length <= 1;
  const primaryRole: WorkspaceRole = member.roles.includes("ADMIN") ? "ADMIN" : "MEMBER";

  const changeRoles = useMutation({
    mutationFn: (role: WorkspaceRole) => workspaceApi.changeMemberRoles(member.memberId, [role]),
    onSuccess: async () => {
      setConfirmDemote(false);
      await refresh();
      toast.success(workspaceWording.text("memberManagement.roleUpdatedToast"));
    },
    onError: (error) => {
      setConfirmDemote(false);
      toast.error(messageFor(error));
    },
  });

  const handleChange = (role: WorkspaceRole) => {
    // Stepping yourself down takes these very controls away, so it is asked rather than done.
    if (isSelf && primaryRole === "ADMIN" && role !== "ADMIN") {
      setConfirmDemote(true);
      return;
    }
    changeRoles.mutate(role);
  };

  return (
    <>
      <Select
        value={primaryRole}
        onChange={(event) => handleChange(event.target.value as WorkspaceRole)}
        disabled={changeRoles.isPending}
        aria-label={`Workspace role for ${member.fullName}`}
        density="compact"
        className="w-[120px] shrink-0"
      >
        {INVITE_ROLES.map((option) => (
          <option key={option} value={option}>
            {titleCase(option)}
          </option>
        ))}
      </Select>
      <ConfirmDialog
        open={confirmDemote}
        title="Make yourself a Member?"
        confirmLabel="Make me a Member"
        confirmDisabled={isLastAdmin}
        pending={changeRoles.isPending}
        onConfirm={() => changeRoles.mutate("MEMBER")}
        onClose={() => setConfirmDemote(false)}
      >
        <p>
          {isLastAdmin
            ? workspaceWording.text("memberManagement.youreTheOnlyAdminMake")
            : workspaceWording.text("memberManagement.youllNoLongerManageThe")}
        </p>
      </ConfirmDialog>
    </>
  );
}

/** An admin's way to take someone off the roster — or to leave, on their own row. */
export function RemoveMemberButton({ member, labelled = false }: { member: Member; labelled?: boolean }) {
  const toast = useToast();
  const { isSelf, refresh } = useRosterRefresh(member);
  const [confirmRemove, setConfirmRemove] = useState(false);

  const remove = useMutation({
    mutationFn: () => workspaceApi.removeMember(member.memberId),
    onSuccess: async () => {
      setConfirmRemove(false);
      await refresh();
      toast.success(isSelf
        ? workspaceWording.text("memberManagement.youLeftTheWorkspaceToast")
        : workspaceWording.text("memberManagement.removedToast", {
          fullName: member.fullName,
        }));
    },
    onError: (error) => {
      setConfirmRemove(false);
      toast.error(messageFor(error));
    },
  });

  return (
    <>
      <button
        type="button"
        aria-label={isSelf ? "Leave workspace" : `Remove ${member.fullName}`}
        title={isSelf ? "Leave workspace" : "Remove from workspace"}
        onClick={() => setConfirmRemove(true)}
        className={
          labelled
            ? "min-h-11 flex-none rounded-md px-3 text-note font-medium text-u-offlimits transition hover:bg-u-offlimits-tint"
            : "grid size-8 flex-none place-items-center rounded-md text-u-text3 transition hover:bg-u-offlimits-tint hover:text-u-offlimits"
        }
      >
        {labelled ? (isSelf ? "Leave" : "Remove") : <Icon d={ICONS.close} size={15} />}
      </button>
      <ConfirmDialog
        open={confirmRemove}
        title={isSelf ? "Leave this workspace?" : `Remove ${member.fullName}?`}
        confirmLabel={isSelf ? "Leave" : "Remove"}
        pending={remove.isPending}
        onConfirm={() => remove.mutate()}
        onClose={() => setConfirmRemove(false)}
      >
        <p>
          {isSelf
            ? workspaceWording.text("memberManagement.youllLoseAccessToThis")
            : workspaceWording.text("memberManagement.losesAccessImmediatelyIfThey", { fullName: member.fullName })}
        </p>
      </ConfirmDialog>
    </>
  );
}

/**
 * Invitations not yet answered. An admin sees each one and can resend or revoke it; everyone else sees only how
 * many there are, so nobody asks for a colleague who has already been asked in.
 */
export function PendingInvitations({ canManage }: { canManage: boolean }) {
  const list = useQuery({
    queryKey: workspaceApi.INVITATIONS_KEY,
    queryFn: workspaceApi.invitations,
    enabled: canManage,
  });
  const pending = useQuery({
    queryKey: workspaceApi.PENDING_INVITATIONS_COUNT_KEY,
    queryFn: workspaceApi.pendingInvitationCount,
    enabled: !canManage,
  });

  // A refused or failed read is not "nobody is waiting": that is the one thing this section exists to say.
  if ((canManage ? list : pending).isError) {
    return (
      <p className="mt-5 text-note text-u-text3">
        {workspaceWording.text("memberManagement.couldntLoadTheInvitationsWaiting")}{" "}
        <button
          type="button"
          onClick={() => void (canManage ? list : pending).refetch()}
          className="font-medium text-u-accent hover:underline"
        >
          Try again
        </button>
      </p>
    );
  }
  if (!canManage) {
    const count = pending.data?.count ?? 0;
    if (count === 0) return null;
    return (
      <p className="mt-5 text-note text-u-text3">
        {count === 1
          ? workspaceWording.text("memberManagement.oneInvitationIsWaiting")
          : workspaceWording.text("memberManagement.invitationsAreWaiting", { count })}
      </p>
    );
  }
  const invitations = list.data ?? [];
  if (invitations.length === 0) return null;

  return (
    <section className="mt-6" aria-labelledby="pending-invitations">
      <h2
        id="pending-invitations"
        className="type-micro-label mb-2 font-mono text-u-text3"
      >
        Outstanding invitations · {invitations.length}
      </h2>
      <div className="rounded-u-card border border-u-border bg-u-raised px-5 py-2">
        {invitations.map((invitation) => (
          <InvitationRow key={invitation.id} invitation={invitation} />
        ))}
      </div>
    </section>
  );
}

function InvitationRow({ invitation }: { invitation: Invitation }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const [isConfirmingRevoke, setIsConfirmingRevoke] = useState(false);

  const settle = () => {
    void queryClient.invalidateQueries({ queryKey: workspaceApi.INVITATIONS_KEY });
    void queryClient.invalidateQueries({ queryKey: workspaceApi.PENDING_INVITATIONS_COUNT_KEY });
  };
  const resend = useMutation({
    mutationFn: () => workspaceApi.resendInvitation(invitation.id),
    onSuccess: () => {
      settle();
      toast.success(workspaceWording.text("memberManagement.invitationReSentToToast", { email: invitation.email }));
    },
    onError: (error) => {
      toast.error(messageFor(error));
      settleIfGone(error);
    },
  });
  const revoke = useMutation({
    mutationFn: () => workspaceApi.revokeInvitation(invitation.id),
    onSuccess: () => {
      setIsConfirmingRevoke(false);
      settle();
      toast.success(workspaceWording.text("memberManagement.invitationRevokedToast"));
    },
    onError: (error) => {
      toast.error(messageFor(error));
      settleIfGone(error);
    },
  });
  // Accepted, revoked or resent by another admin meanwhile: the row is stale, so re-read rather than leave a
  // button that fails the same way every time.
  function settleIfGone(error: unknown) {
    if (codeOf(error) === "NOT_FOUND") {
      setIsConfirmingRevoke(false);
      settle();
    }
  }
  const busy = resend.isPending || revoke.isPending;

  return (
    <div className="flex flex-wrap items-center gap-x-3 gap-y-2 border-t border-u-border py-3 first:border-t-0">
      <div className="min-w-0 basis-full sm:basis-auto sm:flex-1">
        <div className="break-all font-mono text-body sm:truncate">{invitation.email}</div>
        <div className="mt-0.5 font-mono text-meta text-u-text3">
          {titleCase(invitation.role)} · first sent {sentAgo(invitation.createdAt)}
          {invitation.invitedByName && ` · last sent by ${invitation.invitedByName}`}
          {invitation.emailFailed ? (
            <span className="text-u-offlimits"> · email didn't send, resend it</span>
          ) : (
            new Date(invitation.expiresAt).getTime() < Date.now() && (
              <span className="text-u-offlimits"> · link expired, resend to renew</span>
            )
          )}
        </div>
      </div>
      <Button
        variant="secondary"
        size="xs"
        disabled={busy}
        loading={resend.isPending}
        onClick={() => resend.mutate()}
      >
        Resend
      </Button>
      <Button
        variant="ghost"
        size="xs"
        className="text-u-offlimits hover:text-u-offlimits"
        disabled={busy}
        onClick={() => setIsConfirmingRevoke(true)}
      >
        Revoke
      </Button>
      <ConfirmDialog
        open={isConfirmingRevoke}
        title={`Revoke the invitation to ${invitation.email}?`}
        confirmLabel="Revoke"
        pending={revoke.isPending}
        onConfirm={() => revoke.mutate()}
        onClose={() => setIsConfirmingRevoke(false)}
      >
        <p>{workspaceWording.text("memberManagement.theLinkInTheirEmail")}</p>
      </ConfirmDialog>
    </div>
  );
}

export function sentAgo(createdAt: string, now: number = Date.now()): string {
  const days = Math.floor((now - new Date(createdAt).getTime()) / 86_400_000);
  if (days <= 0) return "today";
  if (days === 1) return "yesterday";
  return `${days} days ago`;
}
