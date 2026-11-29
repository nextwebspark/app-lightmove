import { useQuery } from "@tanstack/react-query";
import { useOutletContext, useSearchParams } from "react-router-dom";
import { ICONS } from "../../../components/layout/Icon";
import type { ProjectOutletContext } from "../../../components/layout/ProjectLayout";
import { Spinner } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import { formatRelativeTime } from "../../../lib/format";
import { useAuth } from "../../auth/AuthProvider";
import type { Project } from "../../projects/api/types";
import { canExecuteProjectWork } from "../../projects/lib/access";
import { ProjectDashboardBody, ProjectDashboardRail } from "../../dashboards/components/ProjectDashboards";
import { DASHBOARD_PARAM } from "../../dashboards/components/DashboardRailSection";
import * as reportApi from "../api/reportApi";
import type { Report } from "../api/types";
import { ReportGap } from "../components/ReportGap";
import { ReportNav } from "../components/ReportNav";
import { DiversitySection } from "../sections/DiversitySection";
import { MarketSection } from "../sections/MarketSection";
import { ProgressSection } from "../sections/ProgressSection";
import { RankingSection } from "../sections/RankingSection";
import { RemunerationSection } from "../sections/RemunerationSection";

const CHAPTER_PARAM = "chapter";

const CHAPTERS = [
  { key: "progress", label: "Mapping progress", icon: ICONS.trendingUp },
  { key: "market", label: "Shape of the market", icon: ICONS.globe },
  { key: "comp", label: "Remuneration", icon: ICONS.currency },
  { key: "dei", label: "Diversity & DEI", icon: ICONS.team },
  { key: "ranking", label: "Ranking", icon: ICONS.ranking },
] as const;

type ChapterKey = (typeof CHAPTERS)[number]["key"];

/** Ranks people on their assessments, which a client seat never reads: offered to staff alone, by link as by menu. */
const STAFF_ONLY_CHAPTERS: readonly ChapterKey[] = ["ranking"];

const GROUND = "flex flex-1 bg-u-bg text-u-text";

/** The Reports tab: loads the mandate's report, then renders it one chapter at a time. */
export function ReportsPage() {
  const { project } = useOutletContext<ProjectOutletContext>();
  const { data: report, isPending, isError } = useQuery({
    queryKey: reportApi.REPORT_KEY(project.id),
    queryFn: ({ signal }) => reportApi.getReport(project.id, signal),
    // Always stale, so opening the tab re-reads it. The report is an aggregate of companies, people,
    // the brief and the mandate's dates, and none of their writes invalidate it: under the app's 30s
    // default an executive edited a moment ago was missing from the chapter that counts them.
    staleTime: 0,
  });

  if (isPending) {
    return (
      <div className={`${GROUND} justify-center pt-24 text-u-text3`}>
        <Spinner />
      </div>
    );
  }

  // A report is nothing but stated figures, so a refused read must not fall through to a rendered
  // one: every number on this page would read as a measurement of the search rather than a 403.
  if (isError) {
    return (
      <div className={`${GROUND} items-start justify-center pt-16`}>
        <div className="max-w-[440px]">
          <ReportGap icon={ICONS.lock} title="Couldn't load this report">
            <div className="rounded-[9px] bg-u-sunken px-4 py-3.5 text-xs leading-[1.6] text-u-text2">
              You may no longer have access to this mandate, or the request failed. Reload the page, and ask the
              project lead if it keeps happening.
            </div>
          </ReportGap>
        </div>
      </div>
    );
  }

  return <ReportBody project={project} report={report} />;
}

function ReportBody({ project, report }: { project: Project; report: Report }) {
  const { user } = useAuth();
  const [searchParams] = useSearchParams();
  const isStaff = canExecuteProjectWork(project, user?.id, user?.workspace?.roles);
  const chapters = CHAPTERS.filter((chapter) => isStaff || !STAFF_ONLY_CHAPTERS.includes(chapter.key));
  const requested = searchParams.get(CHAPTER_PARAM);
  const active = chapters[Math.max(chapters.findIndex((chapter) => chapter.key === requested), 0)];
  // A custom dashboard replaces the chapter body; a client seat has none, so the parameter means nothing to them.
  const dashboardId = isStaff ? searchParams.get(DASHBOARD_PARAM) : null;

  return (
    <div className={`${GROUND} flex-col lg:flex-row`}>
      <ReportNav
        chapters={chapters}
        activeKey={dashboardId ? "" : active.key}
        extra={isStaff ? (collapsed) => (
          <ProjectDashboardRail projectId={project.id} activeId={dashboardId} collapsed={collapsed} />
        ) : undefined}
        footer={
          <>
            Talent mapping report, prepared for {project.clientName} — confidential
            {report.aiAssisted && (
              <>
                {" · "}
                <span
                  title="Parts of the research behind this report were drafted with AI and confirmed by our consultants."
                  className="cursor-help underline decoration-dotted underline-offset-2"
                >
                  AI-assisted
                </span>
              </>
            )}
            . Generated{" "}
            {formatRelativeTime(report.head.generatedAt)}, live from the mandate's rows.
            {report.head.truncated && " Row caps were hit: the chapters describe a sample."}
          </>
        }
      />
      <div className="min-w-0 flex-1">
        <div
          className={cn(
            "px-4 pb-[100px] pt-[34px]",
            dashboardId || active.key === "ranking" ? "sm:px-6 lg:px-8" : "max-w-[900px] sm:px-10",
          )}
        >
          {dashboardId ? (
            <ProjectDashboardBody projectId={project.id} dashboardId={dashboardId} />
          ) : (
            <Chapter chapterKey={active.key} project={project} report={report} />
          )}
        </div>
      </div>
    </div>
  );
}

function Chapter({
  chapterKey,
  project,
  report,
}: {
  chapterKey: ChapterKey;
  project: Project;
  report: Report;
}) {
  const { user } = useAuth();
  switch (chapterKey) {
    case "progress":
      return (
        <ProgressSection
          progress={report.progress}
          projectId={project.id}
          showTeam={canExecuteProjectWork(project, user?.id, user?.workspace?.roles)}
        />
      );
    case "market":
      return (
        <MarketSection
          market={report.market}
          universeCount={report.head.universeCount}
          executivesMapped={report.head.executivesMapped}
          currency={report.remuneration.currency}
          projectId={project.id}
        />
      );
    case "comp":
      return <RemunerationSection project={project} remuneration={report.remuneration} />;
    case "dei":
      return <DiversitySection diversity={report.diversity} />;
    case "ranking":
      return <RankingSection project={project} />;
  }
}
