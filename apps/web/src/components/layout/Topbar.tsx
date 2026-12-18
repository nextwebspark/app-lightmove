import { Fragment, useEffect, useState, type ReactNode } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/AuthProvider";
import type { PendingInvitation, WorkspaceSummary } from "../../features/auth/api/types";
import * as authApi from "../../features/auth/api/authApi";
import { invitationLabel, isDeadInvitation } from "../../features/auth/invitationLabel";
import { isPureClient } from "../../features/auth/roles";
import { takeWorkspaceMove } from "../../features/auth/workspaceMoveNotice";
import { CreditChip } from "../../features/billing/components/CreditChip";
import { useHelp } from "../../features/help/HelpProvider";
import { NotificationBell } from "../../features/notifications/components/NotificationBell";
import { WorkspaceMark } from "../../features/workspace/components/WorkspaceMark";
import { useWorkspaceVocabulary } from "../../features/workspace/lib/vocabulary";
import { AppIcon, Avatar, useToast } from "../ui";
import { cn } from "../../lib/cn";
import { messageFor } from "../../lib/errorCodes";
import { useSingleFlight } from "../../lib/useSingleFlight";
import { Icon, ICONS } from "./Icon";
import { useAccountActions, type AccountAction } from "./useAccountActions";
import { useDropdownMenu } from "./useDropdownMenu";

/**
 * The 46px header: the workspace menu on the workspace's own name at the left, the account menu on the avatar at
 * the right — the convention people bring from every other tool — and, for staff, the notification bell. A project passes its people as `actions`, and
 * settings and project screens a breadcrumb led by the workspace menu.
 */
export function Topbar({ breadcrumb, actions, workspaceChrome = true }: {
  breadcrumb?: ReactNode;
  /** Off in the platform console: the credit chip and the bell are a workspace's. */
  workspaceChrome?: boolean;
  /** Drawn beside the avatar — a project header's people. */
  actions?: ReactNode;
}) {
  const { user } = useAuth();
  const toast = useToast();
  const isStaff = !!user?.workspace && !isPureClient(user.workspace.roles);

  useEffect(() => {
    const moved = takeWorkspaceMove();
    if (moved) toast(moved);
  }, [toast]);

  return (
    <header className="relative z-[60] flex h-[46px] flex-none items-center gap-2 px-3.5 sm:gap-3">
      <div className="flex min-w-0 flex-1 items-center">{breadcrumb ?? <WorkspaceMenu />}</div>

      <div className="flex flex-none items-center gap-2.5">
        {workspaceChrome && <CreditChip />}
        {actions}
        {workspaceChrome && isStaff && <NotificationBell />}
        {/* Help is also in the account menu, which is where a phone finds it. */}
        <span className="hidden sm:contents">
          <HelpButton />
        </span>
        {user && <AccountMenu />}
      </div>
    </header>
  );
}

export const CRUMB_SEPARATOR = <span aria-hidden="true" className="text-xs text-u-text3 opacity-40">/</span>;
const CRUMB_LINK =
  "-mx-1.5 whitespace-nowrap rounded-md px-1.5 py-1 text-sm font-medium text-u-text2 hover:bg-u-raised hover:text-u-text";
export const CRUMB_HERE = "min-w-0 truncate whitespace-nowrap text-sm font-semibold text-u-text";

/** The project shell's breadcrumb: `[mark] Workspace / Positions / {client} / {position title}`. */
export function ProjectBreadcrumb({
  clientName,
  positionTitle,
  positionsHref,
}: {
  clientName: string;
  positionTitle: string;
  /** The list the position was opened from, where "Positions" leads back to. */
  positionsHref: string;
}) {
  return (
    <div className="flex min-w-0 items-center gap-2">
      <WorkspaceMenu />
      <span className="hidden items-center gap-2 lg:flex">
        {CRUMB_SEPARATOR}
        <Link to={positionsHref} className={CRUMB_LINK}>Positions</Link>
      </span>
      <span className="hidden min-w-0 shrink items-center gap-2 sm:flex">
        {CRUMB_SEPARATOR}
        <span className="flex min-w-0 items-center gap-1.5 whitespace-nowrap text-sm font-medium text-u-text2">
          <span className="size-1.5 flex-none rounded-full bg-u-accent" />
          <span className="truncate">{clientName}</span>
        </span>
      </span>
      {CRUMB_SEPARATOR}
      <span className={cn(CRUMB_HERE, "flex-1 lg:max-w-[280px] lg:flex-initial")}>{positionTitle}</span>
    </div>
  );
}

/** A workspace screen's breadcrumb: `[mark] Workspace / {section}`. */
export function WorkspaceBreadcrumb({ section }: { section: string | null }) {
  return (
    <div className="flex min-w-0 items-center gap-2">
      <WorkspaceMenu />
      {section && (
        <span className="hidden min-w-0 items-center gap-2 sm:flex">
          {CRUMB_SEPARATOR}
          <span className={CRUMB_HERE}>{section}</span>
        </span>
      )}
    </div>
  );
}

/** The breadcrumb variant: `[mark] Workspace / Settings / {section}`. */
export function SettingsBreadcrumb({ section }: { section: string }) {
  return (
    <div className="flex min-w-0 items-center gap-2">
      <WorkspaceMenu />
      <span className="hidden items-center gap-2 sm:flex">
        {CRUMB_SEPARATOR}
        <span className="whitespace-nowrap text-sm font-medium text-u-text2">Settings</span>
      </span>
      {CRUMB_SEPARATOR}
      <span className={CRUMB_HERE}>{section}</span>
    </div>
  );
}

function WorkspaceMenu() {
  const { user, switchWorkspace, acceptAndSwitch, reload } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const menu = useDropdownMenu();
  const vocabulary = useWorkspaceVocabulary();
  const [busy, setBusy] = useState(false);
  const once = useSingleFlight();

  const workspace = user?.workspace;
  if (!workspace) return null;
  const isAdmin = workspace.roles.includes("ADMIN");
  const isStaff = !isPureClient(workspace.roles);
  const others = user.workspaces.filter((candidate) => candidate.id !== workspace.id);
  const invitations = user.pendingInvitations;

  const go = (path: string) => {
    menu.close();
    navigate(path);
  };

  const moveTo = (work: () => Promise<unknown>) => once(async () => {
    setBusy(true);
    try {
      await work();
      menu.close();
      navigate("/");
    } catch (error) {
      toast.error(messageFor(error));
      // Revoked or lapsed since /me was read: refresh it so the dead entry goes rather than failing every click.
      if (isDeadInvitation(error)) {
        void reload();
      }
    } finally {
      setBusy(false);
    }
  });

  const handleSwitch = (target: WorkspaceSummary) => moveTo(() => switchWorkspace(target.id));

  const handleAccept = (invitation: PendingInvitation) =>
    moveTo(() => acceptAndSwitch(() => authApi.acceptInvitationById(invitation.id)));

  const invitationCount = invitations.length === 1 ? "1 invitation" : `${invitations.length} invitations`;

  return (
    <div className="relative min-w-0 flex-none" ref={menu.rootRef}>
      <button
        ref={menu.triggerRef}
        type="button"
        onClick={menu.toggle}
        {...menu.triggerProps}
        aria-label={`Workspace: ${workspace.name}${invitations.length > 0 ? ` · ${invitationCount}` : ""}`}
        title={workspace.name}
        className={cn(
          "flex min-w-0 items-center gap-2 rounded-lg hover:bg-u-raised aria-expanded:bg-u-raised",
          "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-u-accent",
          "py-[5px] pl-1.5 pr-2",
        )}
      >
        <AppIcon className="h-[22px]" />
        <span aria-hidden="true" className="hidden h-5 w-px flex-none bg-u-border sm:block" />
        <span className="relative flex-none">
          <WorkspaceMark workspace={workspace} size={22} />
          {invitations.length > 0 && (
            <span
              aria-hidden="true"
              className="absolute -right-2 -top-2 grid min-w-4 place-items-center rounded-full bg-u-signal px-1 text-[9.5px] font-semibold leading-4 text-u-bg ring-2 ring-u-bg"
            >
              {invitations.length}
            </span>
          )}
        </span>
        <span
          className="block min-w-0 max-w-[120px] truncate text-body font-semibold text-u-text sm:max-w-[240px]"
        >
          {workspace.name}
        </span>
        <Icon d={ICONS.chevronDown} size={13} className="flex-none text-u-text3" />
      </button>

      {menu.open && (
        <div
          ref={menu.menuRef}
          {...menu.menuProps}
          aria-label="Workspace"
          className="absolute left-0 top-10 z-[80] w-[min(280px,calc(100vw-24px))] rounded-[10px] border border-u-border-strong bg-u-surface p-1.5 shadow-u-e3"
        >
          <div role="presentation" className="mb-1.5 flex items-center gap-2.5 border-b border-u-border p-2.5">
            <WorkspaceMark workspace={workspace} size={30} />
            <div className="min-w-0">
              <div className="truncate text-body font-semibold">{workspace.name}</div>
              <div className="text-meta text-u-text3">Current workspace</div>
            </div>
          </div>

          {invitations.length > 0 && (
            <>
              <MenuHeading>Invitations</MenuHeading>
              {invitations.map((invitation) => (
                <MenuItem key={invitation.id} disabled={busy} onClick={() => void handleAccept(invitation)}>
                  <Icon d={ICONS.userPlus} size={15} className="flex-none" />
                  <span className="min-w-0 flex-1 truncate">
                    {invitationLabel(invitation, workspace.id, vocabulary)}
                  </span>
                  <span className="flex-none text-meta font-medium text-u-accent">Accept</span>
                </MenuItem>
              ))}
              <MenuDivider />
            </>
          )}
          {others.length > 0 && (
            <>
              <MenuHeading>Switch to</MenuHeading>
              {others.map((other) => (
                <MenuItem key={other.id} disabled={busy} onClick={() => void handleSwitch(other)}>
                  <WorkspaceMark workspace={other} size={20} />
                  <span className="min-w-0 flex-1 truncate">{other.name}</span>
                </MenuItem>
              ))}
              <MenuDivider />
            </>
          )}

          {isAdmin && (
            <MenuItem onClick={() => go("/settings/general")}>
              <Icon d={ICONS.settings} size={15} className="flex-none" />
              Workspace settings
            </MenuItem>
          )}
          {isStaff && (
            <MenuItem onClick={() => go("/team")}>
              <Icon d={ICONS.members} size={15} className="flex-none" />
              Team
            </MenuItem>
          )}
          <MenuItem onClick={() => go("/settings/workspaces")}>
            <Icon d={ICONS.allProjects} size={15} className="flex-none" />
            Manage workspaces
          </MenuItem>
          {isStaff && (
            <MenuItem onClick={() => go("/settings/workspaces?create=1")}>
              <Icon d={ICONS.plus} size={15} className="flex-none" />
              Create workspace
            </MenuItem>
          )}
        </div>
      )}
    </div>
  );
}

/** The avatar's menu: the person, not the workspace — their profile, security, theme, and signing out. */
function AccountMenu() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const menu = useDropdownMenu();
  const actions = useAccountActions();
  if (!user) return null;

  const select = (action: AccountAction) => {
    if (action.to) {
      menu.close();
      navigate(action.to);
      return;
    }
    // Help opens a dialog: focus goes back to the avatar first, so closing Help returns there rather than to nothing.
    if (action.key === "help") menu.close(true);
    if (action.key === "extension") menu.close();
    action.onSelect?.();
  };

  return (
    <div className="relative flex-none" ref={menu.rootRef}>
      <button
        ref={menu.triggerRef}
        type="button"
        onClick={menu.toggle}
        {...menu.triggerProps}
        aria-label={`Account: ${user.fullName}`}
        className="flex rounded-full outline-offset-2 hover:ring-2 hover:ring-u-border-strong focus-visible:outline-2 focus-visible:outline-u-accent aria-expanded:ring-2 aria-expanded:ring-u-border-strong"
      >
        <Avatar id={user.id} name={user.fullName} src={user.avatarUrl} />
      </button>

      {menu.open && (
        <div
          ref={menu.menuRef}
          {...menu.menuProps}
          aria-label="Account"
          className="absolute right-0 top-10 z-[80] w-[min(260px,calc(100vw-24px))] rounded-[10px] border border-u-border-strong bg-u-surface p-1.5 shadow-u-e3"
        >
          <div role="presentation" className="mb-1.5 border-b border-u-border p-2.5">
            <div className="truncate text-body font-semibold">{user.fullName}</div>
            <div className="truncate text-meta text-u-text3">{user.email}</div>
          </div>
          {actions.map((action) => (
            <Fragment key={action.key}>
              {(action.key === "signOut" || action.key === "platform") && <MenuDivider />}
              <MenuItem
                role={action.checked === undefined ? "menuitem" : "menuitemcheckbox"}
                checked={action.checked}
                onClick={() => select(action)}
              >
                <Icon d={action.icon} size={15} className="flex-none" />
                <span className="flex-1">{action.label}</span>
                {action.checked !== undefined && (
                  <span aria-hidden="true" className="text-meta text-u-text3">{action.checked ? "On" : "Off"}</span>
                )}
                {action.key === "extension" && (
                  <Icon d={ICONS.externalLink} size={12} className="flex-none text-u-text3" />
                )}
                {action.key === "help" && (
                  <kbd aria-hidden="true" className="font-mono text-meta text-u-text3">?</kbd>
                )}
                {action.key === "platform" && (
                  <span aria-hidden="true" className="text-meta text-u-text3">Uncava staff</span>
                )}
              </MenuItem>
            </Fragment>
          ))}
        </div>
      )}
    </div>
  );
}

/** The ? in the topbar: help for the page you're on, with a dot while something new is unread. */
function HelpButton() {
  const { openHelp, hasUnseenNews } = useHelp();
  return (
    <button
      type="button"
      onClick={() => openHelp()}
      aria-label={hasUnseenNews ? "Help — something new to read" : "Help"}
      title="Help (?)"
      className="relative grid size-8 flex-none place-items-center rounded-full text-u-text2 transition hover:bg-u-raised hover:text-u-text focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-u-accent"
    >
      <Icon d={ICONS.help} size={17} />
      {hasUnseenNews && (
        <span aria-hidden="true" className="absolute right-1 top-1 size-2 rounded-full bg-u-accent ring-2 ring-u-bg" />
      )}
    </button>
  );
}

function MenuItem({
  onClick,
  disabled = false,
  role = "menuitem",
  checked,
  children,
}: {
  onClick: () => void;
  disabled?: boolean;
  role?: "menuitem" | "menuitemcheckbox";
  checked?: boolean;
  children: ReactNode;
}) {
  return (
    <button
      type="button"
      role={role}
      aria-checked={role === "menuitemcheckbox" ? checked : undefined}
      // aria-disabled, not disabled: a busy item keeps its focus, so Escape and the arrows still reach the menu.
      aria-disabled={disabled || undefined}
      onClick={() => {
        if (!disabled) onClick();
      }}
      className={
        "flex w-full items-center gap-2.5 rounded-[7px] px-2.5 py-2 text-left text-[13px] text-u-text2 outline-none " +
        "transition hover:bg-u-raised hover:text-u-text focus-visible:bg-u-raised focus-visible:text-u-text aria-disabled:opacity-60"
      }
    >
      {children}
    </button>
  );
}

function MenuHeading({ children }: { children: ReactNode }) {
  return (
    <div role="presentation" className="px-2.5 pb-1 pt-1.5 font-mono text-[10px] font-semibold uppercase tracking-[0.14em] text-u-text3">
      {children}
    </div>
  );
}

function MenuDivider() {
  return <div role="separator" className="mx-1 my-1.5 h-px bg-u-border" />;
}
