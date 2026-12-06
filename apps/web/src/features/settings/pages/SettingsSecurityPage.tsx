import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Link, useSearchParams } from "react-router-dom";
import { PageHeader } from "../../../components/layout/PageHeader";
import { useToast } from "../../../components/ui";
import { TabList, type TabOption } from "../../../components/ui/TabList";
import { tabPanelProps } from "../../../components/ui/tabPanelProps";
import { messageFor } from "../../../lib/errorCodes";
import { useAuth } from "../../auth/AuthProvider";
import * as authApi from "../../auth/api/authApi";
import { ActiveSessionsCard } from "../components/ActiveSessionsCard";
import { AuditLogPanel } from "../components/AuditLogPanel";
import { ChangePasswordForm } from "../components/ChangePasswordForm";
import { TwoFactorCard } from "../components/TwoFactorCard";
import type { PasswordChangeValues } from "../lib/passwordChangeSchema";
import { settingsWording } from "../wording";

const SESSIONS_QUERY_KEY = ["auth", "sessions"];

type SecurityTab = "account" | "audit-log";

const TABS: readonly TabOption<SecurityTab>[] = [
  { value: "account", label: "Account" },
  { value: "audit-log", label: "Audit log" },
];

const TAB_ID_PREFIX = "security";

/**
 * Settings → Security: the caller's password, two-factor authentication and signed-in devices, and for an admin the
 * workspace's audit log beside them (`?tab=audit-log`). The tab is presentation; the server refuses anyone else.
 */
export function SettingsSecurityPage() {
  const { user } = useAuth();
  const [params, setParams] = useSearchParams();
  const isAdmin = user?.workspace?.roles.includes("ADMIN") ?? false;
  const tab: SecurityTab = isAdmin && params.get("tab") === "audit-log" ? "audit-log" : "account";
  const handleTabChange = (next: SecurityTab) =>
    setParams(
      (current) => {
        const updated = new URLSearchParams(current);
        if (next === "account") updated.delete("tab");
        else updated.set("tab", next);
        return updated;
      },
      { replace: true },
    );
  const toast = useToast();
  const queryClient = useQueryClient();

  const sessions = useQuery({
    queryKey: SESSIONS_QUERY_KEY,
    queryFn: () => authApi.listSessions(),
  });

  const refreshSessions = () => queryClient.invalidateQueries({ queryKey: SESSIONS_QUERY_KEY });

  const revokeSession = useMutation({
    // Wrapped, not passed by reference: react-query hands a mutationFn a context object as a second
    // argument, and the API layer's signature should not quietly widen to absorb it.
    mutationFn: (sessionId: string) => authApi.revokeSession(sessionId),
    onSuccess: async () => {
      await refreshSessions();
      toast(settingsWording.text("settingsSecurityPage.sessionSignedOutToast"));
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  const revokeOtherSessions = useMutation({
    mutationFn: () => authApi.revokeOtherSessions(),
    onSuccess: async ({ revoked }) => {
      await refreshSessions();
      toast(revoked === 1
        ? settingsWording.text("settingsSecurityPage.otherSessionSignedOutToast")
        : settingsWording.text("settingsSecurityPage.otherSessionsSignedOutToast", {
          revoked,
        }));
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  // RequireWorkspace has already resolved the session; this only satisfies the type.
  if (!user) return null;

  const handleChangePassword = async (values: PasswordChangeValues) => {
    await authApi.changePassword({
      currentPassword: values.currentPassword,
      newPassword: values.newPassword,
    });
    // The change revoked every other session, so the list on screen is now wrong.
    await refreshSessions();
    toast(settingsWording.text("settingsSecurityPage.passwordUpdatedToast"));
  };

  const account = (
    <>
      <div className="mb-4 rounded-[10px] border border-u-border bg-u-raised p-5">
        <div className="mb-3.5 text-[13px] font-semibold">Change password</div>
        {user.hasPassword ? (
          <ChangePasswordForm onSave={handleChangePassword} />
        ) : (
          <p className="font-mono text-[11.5px] text-u-text3">
            You sign in with a connected provider, so there is no password to change. To add one,{" "}
            <Link to="/forgot-password">send yourself a set-password link</Link> — proving the mailbox
            is what lets us attach it.
          </p>
        )}
      </div>

      <div className="mb-4">
        <TwoFactorCard hasPassword={user.hasPassword} onSessionsChanged={() => void refreshSessions()} />
      </div>

      <ActiveSessionsCard
        sessions={sessions.data ?? []}
        isLoading={sessions.isPending}
        isError={sessions.isError}
        revokingSessionId={revokeSession.isPending ? revokeSession.variables : null}
        isRevokingOthers={revokeOtherSessions.isPending}
        onRevoke={revokeSession.mutate}
        onRevokeOthers={revokeOtherSessions.mutate}
      />
    </>
  );

  return (
    <>
      <PageHeader
        title="Security"
        subtitle={
          isAdmin
            ? settingsWording.text("settingsSecurityPage.passwordTwoFactorAuthenticationSessions")
            : settingsWording.text("settingsSecurityPage.passwordTwoFactorAuthenticationAnd")
        }
      />
      {isAdmin ? (
        <>
          <TabList label="Security" idPrefix={TAB_ID_PREFIX} tabs={TABS} value={tab} onChange={handleTabChange} className="mb-4" />
          <div {...tabPanelProps(TAB_ID_PREFIX, tab)}>{tab === "audit-log" ? <AuditLogPanel /> : account}</div>
        </>
      ) : (
        account
      )}
    </>
  );
}
