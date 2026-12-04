import { useEffect } from "react";
import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuth } from "../../features/auth/AuthProvider";
import { isPureClient } from "../../features/auth/roles";
import { useBillingOffered } from "../../features/billing/lib/useBilling";
import { cn } from "../../lib/cn";
import { AppShell } from "./AppShell";
import { ICONS } from "./Icon";
import { workspaceTabs } from "./mobile/mobileTabs";
import { type SidebarGroup, type SidebarItem } from "./Sidebar";
import {
  rememberSettingsSection,
  settingsLandingOf,
  settingsSectionOf,
  visibleSettingsSections,
  type SettingsGroupLabel,
} from "./settingsSections";
import { SettingsBreadcrumb } from "./Topbar";

/**
 * The settings pages that are a grid rather than a form. They take the whole main area with a definite
 * height, as Strategy and the Companies stages do in ProjectLayout, so the rows scroll under a fixed
 * toolbar and pager instead of the page scrolling past them.
 */
const GRID_PAGES = new Set(["/settings/templates"]);

/** The settings shell: breadcrumb topbar, the section rail, and a narrower content column than the workspace screens. */
export function SettingsLayout() {
  const { pathname } = useLocation();
  const { user } = useAuth();
  const { offered: billing } = useBillingOffered();

  useEffect(() => rememberSettingsSection(user, pathname, { billing }), [user, pathname, billing]);

  const visible = visibleSettingsSections(user, { billing });
  const groups: SidebarGroup[] = GROUP_ORDER.map((group) => ({
    label: group,
    items: visible
      .filter((section) => section.group === group)
      .map(({ to, label, icon, leavesShell }): SidebarItem => ({ to, label, icon, leavesShell })),
  })).filter((group) => group.items.length > 0);

  const section = settingsSectionOf(pathname);

  return (
    <AppShell
      breadcrumb={<SettingsBreadcrumb section={section?.title ?? section?.label ?? "Settings"} />}
      navGroups={groups}
      navBackLink={{ to: "/", label: "Back to workspace", icon: ICONS.back }}
      mobileTabs={workspaceTabs(isPureClient(user?.workspace?.roles ?? []))}
      mobileTitle="Settings"
      contentClassName={
        GRID_PAGES.has(pathname)
          ? "flex h-full w-full flex-col"
          : cn(
              "mx-auto px-4 pb-[60px] pt-5 sm:px-7 sm:pt-7",
              isWide(pathname) ? "max-w-[1080px]" : "max-w-[760px]",
            )
      }
    >
      <Outlet />
    </AppShell>
  );
}

/** Pages that draw a form beside its preview, or a three-column review, which the narrow column would squeeze. */
const WIDE_PAGES = new Set(["/settings/signature"]);

function isWide(pathname: string): boolean {
  return WIDE_PAGES.has(pathname) || pathname.startsWith("/settings/report-templates/");
}

const GROUP_ORDER: SettingsGroupLabel[] = ["Your account", "Workspace"];

/** `/settings` itself: the section this person last had open, or the one their role most likely came for. */
export function SettingsLanding() {
  const { user } = useAuth();
  const billing = useBillingOffered();
  // A remembered Billing is only reachable once the deployment says it is offered.
  if (billing.isLoading) return null;
  return <Navigate to={settingsLandingOf(user, { billing: billing.offered })} replace />;
}
