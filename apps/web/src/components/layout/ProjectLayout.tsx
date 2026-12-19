import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Outlet, useLocation, useNavigate, useParams } from "react-router-dom";
import { NotFoundPage } from "../../app/NotFoundPage";
import { useAuth } from "../../features/auth/AuthProvider";
import * as projectsApi from "../../features/projects/api/projectsApi";
import { canExecuteProjectWork } from "../../features/projects/lib/access";
import type { Project } from "../../features/projects/api/types";
import {
  ArchivePositionDialog,
  PositionActionsMenu,
  PositionArchivedNotice,
} from "../../features/projects/components/PositionArchive";
import { ProjectPeopleBar } from "../../features/projects/components/ProjectPeopleBar";
import { isArchived } from "../../features/projects/lib/filtering";
import { cn } from "../../lib/cn";
import { Spinner, useToast } from "../ui";
import { AppShell } from "./AppShell";
import { ICONS } from "./Icon";
import { positionTabs } from "./mobile/mobileTabs";
import { PositionQuickActions } from "./mobile/PositionQuickActions";
import { type SidebarGroup } from "./Sidebar";
import * as strategyApi from "../../features/strategy/api/strategyApi";
import * as triageApi from "../../features/triage/api/triageApi";
import { OFFERED_TRIAGE_STAGES } from "../../features/triage/lib/triageStages";
import { ProjectBreadcrumb } from "./Topbar";
import { usePositionsOrigin } from "../../features/projects/lib/positionsOrigin";
import { appShellWording } from "./wording";

/**
 * Tabs whose own content scrolls, so the shell must not. They need a *definite* height to size that
 * region against: `min-height` leaves the wrapper's height auto, an auto-height flex column grows to
 * its content, and the table pushes the page into scrolling instead. `h-full` is opt-in rather than
 * shared because it caps the wrapper — a tab that scrolls normally would have its overflow clipped.
 */
const VIEWPORT_FILLING_TABS = ["/companies/", "/strategy"];

/**
 * Tabs that own the whole main area (no gutter, no 1440px cap): Strategy needs the width for its table;
 * Reports and the brief paint their own ground.
 */
const FULL_BLEED_TABS = ["/companies/", "/strategy", "/reports"];

/**
 * The project workspace shell (Project.dc.html): breadcrumb topbar, the mandate sidebar — Position
 * and Strategy under "Position", the three triage stages under "Market mapping", Outreach under "Engage" for staff
 * (Position.dc.html) — and the routed page. Each page's views are its toolbar's switch, never the rail's.
 * The project itself is resolved from the cached list query; a deep link waits for the load and only
 * shows the not-found screen once the id is confirmed unreadable.
 */
export function ProjectLayout() {
  const { projectId } = useParams();
  const origin = usePositionsOrigin(projectId);
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const toast = useToast();
  const [confirmingArchive, setConfirmingArchive] = useState(false);
  const [quickActionsOpen, setQuickActionsOpen] = useState(false);
  // `includes`, not `endsWith`: the Companies stages are a path segment deep (/companies/universe),
  // so matching only the tail would drop all three back to the gutter-and-cap layout that leaves a
  // wide grid ending in mid-air.
  // Conversations, the sequences list and the sequence editor each own the viewport under the one Outreach header, so
  // moving between them never moves the frame.
  const currentPath = pathname.replace(/\/$/, "");
  const sequencesPath = `/projects/${projectId}/outreach/sequences`;
  const isOutreachWorkspace =
    currentPath === `/projects/${projectId}/outreach` ||
    currentPath === sequencesPath ||
    currentPath.startsWith(`${sequencesPath}/`);
  const fillsViewport = isOutreachWorkspace || VIEWPORT_FILLING_TABS.some((tab) => pathname.includes(tab));
  const isBriefTab = currentPath === `/projects/${projectId}`;
  // The assistant researches the market, so it docks beside Strategy alone; on any other screen it stays shut,
  // and coming back to Strategy finds it as it was left.
  const isStrategyTab = currentPath === `/projects/${projectId}/strategy`;
  const fullBleed = isBriefTab || isOutreachWorkspace || FULL_BLEED_TABS.some((tab) => pathname.includes(tab));

  const { data: projects, isPending } = useQuery({
    queryKey: projectsApi.PROJECTS_KEY,
    queryFn: projectsApi.projects,
  });
  const project = projects?.find((p) => p.id === projectId);

  // Undefined on a refused or still-loading read, which is what the rail wants: no badge at all
  // rather than a zero nobody has read.
  const { data: triageCounts } = useQuery({
    queryKey: triageApi.TRIAGE_COUNTS_KEY(projectId ?? ""),
    queryFn: ({ signal }) => triageApi.getTriageCounts(projectId!, signal),
    enabled: Boolean(projectId),
  });

  const { user } = useAuth();
  const isStaff = project ? canExecuteProjectWork(project, user?.id, user?.workspace?.roles) : false;

  // Docked for staff alone (every assistant route asks WORK_EXECUTE), in either mode, until Strategy's read says the
  // switch is off: waiting for the read would snap a remembered panel in late on every cold visit, the common case.
  const mayDockAssistant = isStrategyTab && isStaff;
  const { data: strategy } = useQuery({
    queryKey: strategyApi.STRATEGY_KEY(projectId ?? ""),
    queryFn: () => strategyApi.getStrategy(projectId!),
    enabled: mayDockAssistant,
  });

  if (!project) {
    if (isPending) {
      return (
        <div className="flex min-h-dvh items-center justify-center">
          <Spinner />
        </div>
      );
    }
    // Not a redirect to the list: a deleted mandate and one the caller is not seated on both land
    // here, and neither is a navigation the user asked for.
    return (
      <NotFoundPage
        title="We couldn't open that position"
        body={appShellWording.text("projectLayout.itMayHaveBeenDeleted")}
      />
    );
  }

  const base = `/projects/${project.id}`;
  const groups: SidebarGroup[] = [
    {
      label: "Position",
      items: [
        { to: base, label: "Brief", icon: ICONS.position, end: true },
        { to: `${base}/strategy`, label: "Strategy", icon: ICONS.strategy },
      ],
    },
    {
      label: "Market mapping",
      // The three triage stages, each its own page: a consultant works one at a time and sends a
      // colleague the shortlist, not "the Companies screen, then the second tab".
      items: OFFERED_TRIAGE_STAGES.map((stage) => ({
        to: `${base}/companies/${stage.slug}`,
        label: stage.label,
        icon: stage.icon,
        count: triageCounts?.[stage.status],
      })),
    },
    ...(isStaff
      ? [{ label: "Engage", items: [{ to: `${base}/outreach`, label: "Outreach", icon: ICONS.outreach }] }]
      : []),
    {
      label: "Project",
      items: [
        { to: `${base}/reports`, label: "Dashboard", icon: ICONS.dashboard },
        { to: `${base}/team`, label: "Team & access", icon: ICONS.team },
      ],
    },
  ];

  return (
    <AppShell
      mobileTabs={positionTabs(project.id, isStaff)}
      mobileTitle={project.positionTitle}
      onQuickAction={isStaff && !isArchived(project) ? () => setQuickActionsOpen(true) : undefined}
      breadcrumb={
        <ProjectBreadcrumb
          clientName={project.clientName}
          positionTitle={project.positionTitle}
          // The crumb says Positions, so it leads to a list of them, never the business units it might have come from.
          positionsHref={origin.path.startsWith("/clients") ? "/" : origin.path}
        />
      }
      topbarActions={
        <div className="flex min-w-0 items-center gap-1">
          {/* A phone gives the position's title the room; the team is under More → Team & access. */}
          <span className="hidden sm:contents">
            <ProjectPeopleBar project={project} />
          </span>
          <PositionActionsMenu project={project} onArchive={() => setConfirmingArchive(true)} />
        </div>
      }
      notice={isArchived(project) ? <PositionArchivedNotice project={project} /> : undefined}
      navGroups={groups.filter((group) => group.items.length > 0)}
      navBackLink={{ to: origin.path, label: origin.label, title: `Back to ${origin.label}`, icon: ICONS.back }}
      assistantContext={`${project.clientName} · ${project.positionTitle}`}
      assistantProjectId={mayDockAssistant && strategy?.assistantOffered !== false ? project.id : null}
      /* Wider than the mockups' 1160px on purpose — see WorkspaceLayout for the reasoning. */
      contentClassName={cn(
        fullBleed ? "flex min-h-full w-full flex-col" : "mx-auto max-w-[1440px] px-4 pb-[60px] pt-5 sm:px-7 sm:pt-7",
        fillsViewport && "flex h-full flex-col",
      )}
    >
      <Outlet context={{ project } satisfies ProjectOutletContext} />
      {isStaff && (
        <PositionQuickActions
          projectId={project.id}
          open={quickActionsOpen}
          onClose={() => setQuickActionsOpen(false)}
        />
      )}
      {confirmingArchive && (
        <ArchivePositionDialog
          project={project}
          onClose={() => setConfirmingArchive(false)}
          onArchived={() => {
            setConfirmingArchive(false);
            toast.success(appShellWording.text("projectLayout.archivedToast", {
              positionTitle: project.positionTitle,
            }));
            navigate(origin.path.startsWith("/clients") ? "/" : origin.path);
          }}
        />
      )}
    </AppShell>
  );
}

/** What the shell hands the routed pages — the resolved project, for heroes and headers. */
export interface ProjectOutletContext {
  project: Project;
}
