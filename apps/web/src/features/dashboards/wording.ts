import { defineWording } from "../../lib/wording/wording";

/** The Dashboards screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const dashboardsWording = defineWording(
  "dashboards",
  { page: "Dashboards" },
  {
    "chartCard.thisChartIsNoLonger": {
      kind: "description",
      area: "Chart card",
      text: "This chart is no longer available. Remove it, or pick a replacement from the library.",
    },
    "chartCard.couldntLoadThisChartReload": {
      kind: "description",
      area: "Chart card",
      text: "Couldn't load this chart. Reload the page, and ask {askWhom} if it keeps happening.",
    },
    "chartCard.thisDataNoLongerFits": {
      kind: "description",
      area: "Chart card",
      text: "This data no longer fits the {chartLabels} chart type. Use the pencil to pick another way to show it.",
    },
    "chartLibraryDrawer.noChartMatchesThatSearch": {
      kind: "description",
      area: "Chart library drawer",
      text: "No chart matches that search.",
    },
    "chartLibraryDrawer.onlyTheChartTypesThat": {
      kind: "description",
      area: "Chart library drawer",
      text: "Only the chart types that fit this data can be picked.",
    },
    "chartLibraryDrawer.couldntLoadAPreviewThe": {
      kind: "description",
      area: "Chart library drawer",
      text: "Couldn't load a preview. The chart can still be added.",
    },
    "dashboardChart.showingTheLargestGroupsThe": {
      kind: "description",
      area: "Dashboard chart",
      text: "Showing the largest groups; the rest are folded into Other.",
    },
    "dashboardChart.showingTheLargestGroupsOnly": {
      kind: "description",
      area: "Dashboard chart",
      text: "Showing the largest groups only.",
    },
    "dashboardChart.nothingToShowYet": { kind: "description", area: "Dashboard chart", text: "Nothing to show yet." },
    "dashboardChart.fewerThanRecorded": { kind: "description", area: "Dashboard chart", text: "Fewer than 3 recorded" },
    "dashboardGrid.thereIsntRoomHereTo": {
      kind: "description",
      area: "Dashboard grid",
      text: "There isn't room here to move or resize charts. Widen the window to arrange them; you can still add, change and remove charts.",
    },
    "dashboardView.dashboardSavedToast": { kind: "toast", area: "Dashboard view", text: "Dashboard saved" },
    "dashboardView.aDashboardCanHoldUpToast": {
      kind: "toast",
      area: "Dashboard view",
      text: "A dashboard can hold up to {maxCharts} charts. Remove one to add another.",
    },
    "dashboardView.chartUpdatedToast": { kind: "toast", area: "Dashboard view", text: "Chart updated" },
    "dashboardView.dashboardDuplicatedToast": { kind: "toast", area: "Dashboard view", text: "Dashboard duplicated" },
    "dashboardView.sharedByATeammateRead": {
      kind: "description",
      area: "Dashboard view",
      text: "Shared by a teammate — read only · {liveNote}",
    },
    "dashboardView.sharedWith": {
      kind: "description",
      area: "Dashboard view",
      text: "Shared with {sharedWith} · {liveNote}",
    },
    "dashboardView.onlyYouCanSeeThis": {
      kind: "description",
      area: "Dashboard view",
      text: "Only you can see this dashboard · {liveNote}",
    },
    "dashboardView.onlyYouCanSeeThisToast": {
      kind: "toast",
      area: "Dashboard view",
      text: "Only you can see this dashboard now",
    },
    "dashboardView.sharedWithToast": { kind: "toast", area: "Dashboard view", text: "Shared with {sharedWith}" },
    "dashboardView.dragAChartAnywhereTo": {
      kind: "description",
      area: "Dashboard view",
      text: "Drag a chart anywhere to move it, and its edge or corner to resize it. The pencil changes its chart type and options. Nothing changes for anyone else until you save.",
    },
    "dashboardView.nothingOnThisDashboardYet": {
      kind: "empty-state",
      area: "Dashboard view",
      text: "Nothing on this dashboard yet",
    },
    "dashboardView.pickFromTheLibraryOf": {
      kind: "description",
      area: "Dashboard view",
      text: "Pick from the library of ready-made charts, choose how each one is drawn, then arrange them your way.",
    },
    "dashboardView.dashboardRenamedToast": { kind: "toast", area: "Dashboard view", text: "Dashboard renamed" },
    "dashboardView.onlyThisArrangementGoesNo": {
      kind: "description",
      area: "Dashboard view",
      text: "Only this arrangement goes. No data is touched. Anyone it was shared with loses it too.",
    },
    "dashboardView.deletedToast": { kind: "toast", area: "Dashboard view", text: "{name} deleted" },
    "projectDashboards.onlyYouSeeItUntil": {
      kind: "description",
      area: "Project dashboards",
      text: "Only you see it until you share it with the position's team.",
    },
    "projectDashboards.dashboardCreatedToast": { kind: "toast", area: "Project dashboards", text: "Dashboard created" },
    "projectDashboards.thisDashboardNoLongerExists": {
      kind: "description",
      area: "Project dashboards",
      text: "This dashboard no longer exists, or it is no longer shared with you. Pick another under Your dashboards.",
    },
    "workspaceDashboardsPage.onlyYouSeeItUntil": {
      kind: "description",
      area: "Workspace dashboards page",
      text: "Only you see it until you share it with the workspace team.",
    },
    "workspaceDashboardsPage.dashboardCreatedToast": {
      kind: "toast",
      area: "Workspace dashboards page",
      text: "Dashboard created",
    },
    "workspaceDashboardsPage.youMayNoLongerHave": {
      kind: "empty-state",
      area: "Workspace dashboards page",
      text: "You may no longer have access to them, or the request failed. Reload the page, and ask an admin if it keeps happening.",
    },
    "workspaceDashboardsPage.buildOneFromFiguresAcross": {
      kind: "empty-state",
      area: "Workspace dashboards page",
      text: "Build one from figures across every open position: pipeline by stage, research pace, positions at risk.",
    },
  },
);
