import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Outlet, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { AuthProvider } from "../../auth/AuthProvider";
import * as authApi from "../../auth/api/authApi";
import * as clientsApi from "../../clients/api/clientsApi";
import * as workspaceApi from "../../workspace/api/workspaceApi";
import * as projectsApi from "../api/projectsApi";
import type { Project } from "../api/types";
import { TeamAccessPage } from "./TeamAccessPage";
import { FOLLOWING_DATE_TIME } from "../../../test/fixtures/user";

vi.mock("../../auth/api/authApi");
vi.mock("../api/projectsApi", async (importOriginal) => ({
  // Keys are real; only the calls are mocked.
  ...(await importOriginal<typeof import("../api/projectsApi")>()),
  attachRepresentative: vi.fn(),
  detachRepresentative: vi.fn(),
  inviteRepresentativeToProject: vi.fn(),
  putProjectMember: vi.fn(),
  removeProjectMember: vi.fn(),
}));
vi.mock("../../workspace/api/workspaceApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../workspace/api/workspaceApi")>()),
  members: vi.fn(),
}));
vi.mock("../../clients/api/clientsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../clients/api/clientsApi")>()),
  client: vi.fn(),
  inviteRepresentative: vi.fn(),
}));
vi.mock("../../../lib/apiClient", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../lib/apiClient")>()),
  restoreSession: vi.fn(),
  setAccessToken: vi.fn(),
}));

const { restoreSession } = await import("../../../lib/apiClient");

/**
 * The Team & access tab: the staff table with its one-role-per-seat chips, the attached client
 * contacts with their attachment state, the manage affordances behind the lead/workspace-admin gate,
 * and the pure-client rendering that must never touch the staff-only client registry.
 */
describe("TeamAccessPage", () => {
  const admin = {
    id: "u1",
    email: "alok@firm.example",
    fullName: "Alok Kumar",
    title: null,
    avatarUrl: null,
    avatarEditable: true,
    phone: null,
    linkedinUrl: null,
    emailVerified: true,
    hasPassword: true,
    timezone: "Asia/Dubai",
    dateTime: FOLLOWING_DATE_TIME,
    language: { effective: "en", own: null, workspace: "en" },
    platformActions: [],
    pendingInvitations: [],
    startPage: null,
    termsUpdateRequired: false,
    termsVersion: "2026-07-01",
  workspaces: [],
    workspace: {
      id: "w1",
      name: "Firm",
      slug: "firm",
      logoMark: "F",
      mode: "COMPANY" as const,
      emailDomain: "firm.example",
      joinedAt: null,
      company: null,
      roles: ["ADMIN" as const],
    },
  };

  const researcher = {
    ...admin,
    id: "u2",
    email: "sara@firm.example",
    fullName: "Sara Al-Mansour",
    workspace: { ...admin.workspace, roles: ["MEMBER" as const] },
  };

  const pureClient = {
    ...admin,
    id: "u9",
    email: "rep@beta-client.example",
    fullName: "Ext Rep",
    workspace: { ...admin.workspace, roles: ["CLIENT" as const] },
  };

  const project: Project = {
    id: "p1",
    clientId: "c1",
    clientName: "Beta Client",
    clientLogoUrl: null,
    positionTitle: "CFO Search",
    stage: "MAPPING",
    health: "OK",
    targetDate: null,
    projectType: "SEARCH",
    startDate: null,
    deliveryDate: null,
    mappingTargetDate: null,
    team: [
      {
        memberId: "m1",
        userId: "u1",
        fullName: "Alok Kumar",
        avatarUrl: null,
        workspaceRoles: ["ADMIN"],
        projectRoles: ["LEAD"],
      },
      {
        memberId: "m2",
        userId: "u2",
        fullName: "Sara Al-Mansour",
        avatarUrl: null,
        workspaceRoles: ["MEMBER"],
        projectRoles: ["RESEARCHER"],
      },
      // A pure-client seat: it belongs to the Client section below, never the staff table.
      {
        memberId: "m9",
        userId: "u9",
        fullName: "Ext Rep",
        avatarUrl: null,
        workspaceRoles: ["CLIENT"],
        projectRoles: ["CLIENT"],
      },
    ],
    representatives: [
      {
        representativeId: "r1",
        fullName: "Seated Rep",
        position: "Chair",
        email: "seated@beta-client.example",
        avatarUrl: null,
        status: "ACTIVE",
      },
      {
        representativeId: "r2",
        fullName: "Pending Rep",
        position: "CHRO",
        email: "pending@beta-client.example",
        avatarUrl: null,
        status: "INVITED",
      },
    ],
    companies: 0,
    candidates: 0,
    mappedCandidates: 0,
    engagedCandidates: 0,
    mappedCompanies: 0,
    createdAt: "2026-07-13T10:00:00Z",
    archivedAt: null,
    archivedByName: null,
  };

  // The page reads the project from ProjectLayout's outlet — a bare shell stands in for the layout.
  const renderPage = () =>
    render(
      <MemoryRouter initialEntries={["/projects/p1/team"]}>
        <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
          <AuthProvider>
            <ToastProvider>
              <Routes>
                <Route element={<Outlet context={{ project }} />}>
                  <Route path="/projects/:projectId/team" element={<TeamAccessPage />} />
                </Route>
              </Routes>
            </ToastProvider>
          </AuthProvider>
        </QueryClientProvider>
      </MemoryRouter>,
    );

  beforeEach(() => {
    // resetAllMocks strips implementations set in the mock factory, so they are set here or not at all.
    vi.resetAllMocks();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(workspaceApi.members).mockResolvedValue([]);
  });

  const registry = {
    id: "c1",
    name: "Beta Client",
    sector: "Energy",
    hqCountry: null,
    hqCity: null,
    logoUrl: null,
    domain: null,
    offLimitsNote: null,
    notes: null,
    notesFormat: "plain" as const,
    activeMandates: 1,
    deliveredMandates: 0,
    apolloAccountId: null,
    persona: { summary: null, sectors: [], competitors: [], geographies: [], notes: null },
    representatives: [],
    mandates: [],
  };

  const teamGrid = () => screen.findByRole("table", { name: "Project team" });

  it("lists the staff seats with their one role, and leaves client contacts out of the table", async () => {
    vi.mocked(authApi.me).mockResolvedValue(admin);
    vi.mocked(clientsApi.client).mockResolvedValue(registry);

    renderPage();

    // Both the grid and its below-`md` card stack are in the DOM — jsdom applies no CSS — so a seat
    // matches twice unscoped. The grid is the one the assertions read.
    const grid = await teamGrid();
    expect(within(grid).getByText("Alok Kumar")).toBeInTheDocument();
    expect(screen.getByText(/2 members$/)).toBeInTheDocument();

    // Sara's seat: Researcher held, Lead offered.
    const sara = within(grid).getByRole("radiogroup", { name: "Project role for Sara Al-Mansour" });
    expect(within(sara).getByRole("radio", { name: "Researcher" })).toBeChecked();
    expect(within(sara).getByRole("radio", { name: "Lead" })).not.toBeChecked();

    // The pure-client seat is a contact, not a team member — it has no role chips.
    expect(
      screen.queryByRole("radiogroup", { name: "Project role for Ext Rep" }),
    ).not.toBeInTheDocument();
  });

  it("names the hiring side in the workspace's own words", async () => {
    vi.mocked(authApi.me).mockResolvedValue(admin);
    vi.mocked(clientsApi.client).mockResolvedValue(registry);

    renderPage();

    expect(await screen.findByRole("heading", { name: "Business unit" })).toBeInTheDocument();
    expect(screen.getByText("The business unit and the hiring managers we report to there")).toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Client" })).not.toBeInTheDocument();
  });

  it("keeps the mockup's Client heading at an agency", async () => {
    vi.mocked(authApi.me).mockResolvedValue({ ...admin, workspace: { ...admin.workspace, mode: "AGENCY" as const } });
    vi.mocked(clientsApi.client).mockResolvedValue(registry);

    renderPage();

    expect(await screen.findByRole("heading", { name: "Client" })).toBeInTheDocument();
    expect(
      screen.getByText("The client organisation and the people we report to on their side"),
    ).toBeInTheDocument();
  });

  it("moves a member's role with one call when the other chip is clicked", async () => {
    vi.mocked(authApi.me).mockResolvedValue(admin);
    vi.mocked(clientsApi.client).mockResolvedValue(registry);
    vi.mocked(projectsApi.putProjectMember).mockResolvedValue(project);

    renderPage();

    const sara = within(await teamGrid()).getByRole("radiogroup", {
      name: "Project role for Sara Al-Mansour",
    });
    await userEvent.click(within(sara).getByRole("radio", { name: "Lead" }));

    expect(projectsApi.putProjectMember).toHaveBeenCalledWith("p1", "m2", "LEAD");
  });

  it("locks the sole lead's row and offers removal for everyone else", async () => {
    vi.mocked(authApi.me).mockResolvedValue(admin);
    vi.mocked(clientsApi.client).mockResolvedValue(registry);
    vi.mocked(projectsApi.removeProjectMember).mockResolvedValue(project);

    renderPage();

    const grid = await teamGrid();

    // Alok is the only lead: the server would refuse, so the row shows a padlock instead of a trash.
    expect(within(grid).getAllByTitle("A mandate must keep a lead — make someone else lead first"))
      .not.toHaveLength(0);
    expect(within(grid).queryByLabelText("Remove Alok Kumar")).not.toBeInTheDocument();

    // The same invariant, said the same way one column left: demoting them would 409, so the chip
    // refuses the click rather than letting it through to a toast.
    const alok = within(grid).getByRole("radiogroup", { name: "Project role for Alok Kumar" });
    expect(within(alok).getByRole("radio", { name: "Researcher" })).toBeDisabled();

    await userEvent.click(within(grid).getByLabelText("Remove Sara Al-Mansour"));
    const dialog = await screen.findByRole("dialog", { name: /Remove Sara Al-Mansour from/ });
    expect(dialog).toHaveTextContent("They'll lose access to this position.");
    expect(projectsApi.removeProjectMember).not.toHaveBeenCalled();

    await userEvent.click(within(dialog).getByRole("button", { name: "Remove" }));
    expect(projectsApi.removeProjectMember).toHaveBeenCalledWith("p1", "m2");
  });

  it("says plainly that removing your own seat takes your access with it", async () => {
    vi.mocked(authApi.me).mockResolvedValue({ ...researcher, workspace: { ...admin.workspace } });
    vi.mocked(clientsApi.client).mockResolvedValue(registry);

    renderPage();

    await userEvent.click(within(await teamGrid()).getByLabelText("Remove Sara Al-Mansour"));
    const dialog = await screen.findByRole("dialog", { name: /Remove yourself from/ });
    expect(dialog).toHaveTextContent("You'll lose access to this position immediately.");

    await userEvent.click(within(dialog).getByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(projectsApi.removeProjectMember).not.toHaveBeenCalled();
  });

  it("gives a researcher the read-only banner and no manage affordances", async () => {
    vi.mocked(authApi.me).mockResolvedValue(researcher);
    vi.mocked(clientsApi.client).mockResolvedValue(registry);

    renderPage();

    expect(
      await screen.findByText(
        "You have view-only access to team roles. Ask a project lead to make changes.",
      ),
    ).toBeInTheDocument();
    expect(screen.queryByText("Add team member")).not.toBeInTheDocument();
    expect(screen.queryByLabelText("Remove Sara Al-Mansour")).not.toBeInTheDocument();

    const sara = within(await teamGrid()).getByRole("radiogroup", {
      name: "Project role for Sara Al-Mansour",
    });
    expect(within(sara).getByRole("radio", { name: "Lead" })).toBeDisabled();
  });

  it("seats a colleague from the directory at the role picked on their row", async () => {
    vi.mocked(authApi.me).mockResolvedValue(admin);
    vi.mocked(clientsApi.client).mockResolvedValue(registry);
    vi.mocked(workspaceApi.members).mockResolvedValue([
      {
        memberId: "m1",
        userId: "u1",
        fullName: "Alok Kumar",
        email: "alok@firm.example",
        title: null,
        avatarUrl: null,
        roles: ["ADMIN"],
        joinedAt: null,
      },
      {
        memberId: "m3",
        userId: "u3",
        fullName: "Omar Khalil",
        email: "omar@firm.example",
        title: null,
        avatarUrl: null,
        roles: ["MEMBER"],
        joinedAt: null,
      },
    ]);
    vi.mocked(projectsApi.putProjectMember).mockResolvedValue(project);

    renderPage();

    await userEvent.click(await screen.findByText("Add team member"));
    // Alok already staffs the mandate; only Omar is addable.
    expect(await screen.findByText("Omar Khalil")).toBeInTheDocument();
    expect(screen.queryByText("Alok Kumar", { selector: "div.text-\\[13px\\]" })).not.toBeInTheDocument();

    await userEvent.selectOptions(screen.getByLabelText("Role for Omar Khalil"), "LEAD");
    await userEvent.click(screen.getByRole("button", { name: "Add" }));

    expect(projectsApi.putProjectMember).toHaveBeenCalledWith("p1", "m3", "LEAD");
  });

  it("shows every attached contact with its attachment state, for an admin", async () => {
    vi.mocked(authApi.me).mockResolvedValue(admin);
    vi.mocked(clientsApi.client).mockResolvedValue({
      id: "c1",
      name: "Beta Client",
      sector: "Energy",
      hqCountry: null,
      hqCity: null,
      logoUrl: null,
      domain: null,
      offLimitsNote: null,
      notes: null,
      notesFormat: "plain" as const,
      activeMandates: 1,
      deliveredMandates: 0,
      apolloAccountId: null,
      persona: { summary: null, sectors: [], competitors: [], geographies: [], notes: null },
      representatives: [],
      mandates: [],
    });

    renderPage();

    expect(await screen.findByText("Seated Rep")).toBeInTheDocument();
    expect(screen.getByText("Active")).toBeInTheDocument();
    expect(screen.getByText("Pending Rep")).toBeInTheDocument();
    expect(screen.getByText("Invite sent")).toBeInTheDocument();
    expect(screen.getByText("Add contact")).toBeInTheDocument();
  });

  it("detaches a contact from its trash button", async () => {
    vi.mocked(authApi.me).mockResolvedValue(admin);
    vi.mocked(clientsApi.client).mockResolvedValue({
      id: "c1",
      name: "Beta Client",
      sector: null,
      hqCountry: null,
      hqCity: null,
      logoUrl: null,
      domain: null,
      offLimitsNote: null,
      notes: null,
      notesFormat: "plain" as const,
      activeMandates: 1,
      deliveredMandates: 0,
      apolloAccountId: null,
      persona: { summary: null, sectors: [], competitors: [], geographies: [], notes: null },
      representatives: [],
      mandates: [],
    });
    vi.mocked(projectsApi.detachRepresentative).mockResolvedValue({ ...project, representatives: [] });

    renderPage();

    await userEvent.click(await screen.findByLabelText("Remove Pending Rep"));
    const dialog = await screen.findByRole("dialog", { name: /Remove Pending Rep from/ });
    await userEvent.click(within(dialog).getByRole("button", { name: "Remove" }));
    expect(projectsApi.detachRepresentative).toHaveBeenCalledWith("p1", "r2");
  });

  it("marks already-attached people 'Added' in the modal and attaches the rest", async () => {
    vi.mocked(authApi.me).mockResolvedValue(admin);
    vi.mocked(clientsApi.client).mockResolvedValue({
      id: "c1",
      name: "Beta Client",
      sector: "Energy",
      hqCountry: null,
      hqCity: null,
      logoUrl: null,
      domain: null,
      offLimitsNote: null,
      notes: null,
      notesFormat: "plain" as const,
      activeMandates: 1,
      deliveredMandates: 0,
      apolloAccountId: null,
      persona: { summary: null, sectors: [], competitors: [], geographies: [], notes: null },
      representatives: [
        { id: "r1", fullName: "Seated Rep", position: "Chair", email: "seated@beta-client.example", status: "ACTIVE", invitationExpired: false, emailFailed: false },
        { id: "r3", fullName: "Fresh Rep", position: null, email: "fresh@beta-client.example", status: "INVITED", invitationExpired: false, emailFailed: false },
      ],
      mandates: [],
    });
    vi.mocked(projectsApi.attachRepresentative).mockResolvedValue(project);

    renderPage();

    await userEvent.click(await screen.findByText("Add contact"));
    expect(await screen.findByText("Added")).toBeInTheDocument();

    await userEvent.click(screen.getByText("Add"));
    expect(projectsApi.attachRepresentative).toHaveBeenCalledWith("p1", "r3");
  });

  it("invites a new contact and attaches them in a single call", async () => {
    vi.mocked(authApi.me).mockResolvedValue(admin);
    vi.mocked(clientsApi.client).mockResolvedValue({
      id: "c1",
      name: "Beta Client",
      sector: "Energy",
      hqCountry: null,
      hqCity: null,
      logoUrl: null,
      domain: null,
      offLimitsNote: null,
      notes: null,
      notesFormat: "plain" as const,
      activeMandates: 1,
      deliveredMandates: 0,
      apolloAccountId: null,
      persona: { summary: null, sectors: [], competitors: [], geographies: [], notes: null },
      representatives: [],
      mandates: [],
    });
    vi.mocked(projectsApi.inviteRepresentativeToProject).mockResolvedValue(project);

    renderPage();

    await userEvent.click(await screen.findByText("Add contact"));
    await userEvent.click(screen.getByRole("button", { name: "Invite by email" }));
    await userEvent.type(screen.getByPlaceholderText("e.g. Amir Haddad"), "Fresh Rep");
    await userEvent.type(screen.getByPlaceholderText("name@company.com"), "fresh@beta-client.example");
    await userEvent.click(screen.getByText("Send invite"));

    // One request, not a registry write followed by an attach that can fail on its own.
    expect(projectsApi.inviteRepresentativeToProject).toHaveBeenCalledWith("p1", {
      fullName: "Fresh Rep",
      position: undefined,
      email: "fresh@beta-client.example",
    });
    expect(clientsApi.inviteRepresentative).not.toHaveBeenCalled();
  });

  it("renders read-only for a pure client, without touching the client registry", async () => {
    vi.mocked(authApi.me).mockResolvedValue(pureClient);

    renderPage();

    expect(await screen.findByText("Seated Rep")).toBeInTheDocument();
    expect(screen.getByText("Pending Rep")).toBeInTheDocument();
    expect(screen.queryByText("Add contact")).not.toBeInTheDocument();
    expect(screen.queryByLabelText("Remove Seated Rep")).not.toBeInTheDocument();
    // The registry is a staff surface — a pure client's page must never request it.
    expect(clientsApi.client).not.toHaveBeenCalled();
  });
});
