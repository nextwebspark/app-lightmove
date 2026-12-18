import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, useLocation } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../components/ui";
import { AssistantProvider } from "../features/assistant/AssistantProvider";
import { ASSISTANT_OPEN_KEY } from "../features/assistant/assistantStorage";
import { AuthProvider } from "../features/auth/AuthProvider";
import * as authApi from "../features/auth/api/authApi";
import * as clientsApi from "../features/clients/api/clientsApi";
import * as consentApi from "../features/oauth/api/oauthConsentApi";
import * as evalApi from "../features/platform/evals/api/evalApi";
import * as variableApi from "../features/platform/variables/api/variableApi";
import * as promptApi from "../features/platform/prompts/api/promptApi";
import { detail as promptDetail, model as aiModel } from "../features/platform/prompts/pages/promptFixtures";
import * as projectsApi from "../features/projects/api/projectsApi";
import * as strategyApi from "../features/strategy/api/strategyApi";
import * as templateAdminApi from "../features/templates/api/templateAdminApi";
import * as triageApi from "../features/triage/api/triageApi";
import * as workspaceApi from "../features/workspace/api/workspaceApi";
import { AppRoutes } from "./routes";
import { FOLLOWING_DATE_TIME, WORKSPACE_DATE_TIME } from "../test/fixtures/user";

vi.mock("../features/auth/api/authApi");
vi.mock("../features/oauth/api/oauthConsentApi");
vi.mock("../features/projects/api/projectsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../features/projects/api/projectsApi")>()),
  projects: vi.fn(),
}));
vi.mock("../features/clients/api/clientsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../features/clients/api/clientsApi")>()),
  clients: vi.fn(),
}));
vi.mock("../features/strategy/api/strategyApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../features/strategy/api/strategyApi")>()),
  getStrategy: vi.fn(),
}));
vi.mock("../features/triage/api/triageApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../features/triage/api/triageApi")>()),
  getTriageCounts: vi.fn(),
}));
vi.mock("../features/templates/api/templateAdminApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../features/templates/api/templateAdminApi")>()),
  listTemplates: vi.fn(),
  getTemplate: vi.fn(),
}));
vi.mock("../features/platform/prompts/api/promptApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../features/platform/prompts/api/promptApi")>()),
  getPrompt: vi.fn(),
  getPromptBody: vi.fn(),
  listAiModels: vi.fn(),
}));
vi.mock("../features/platform/variables/api/variableApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../features/platform/variables/api/variableApi")>()),
  listVariables: vi.fn(),
}));
vi.mock("../features/platform/evals/api/evalApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../features/platform/evals/api/evalApi")>()),
  listDatasets: vi.fn(),
}));
vi.mock("../features/workspace/api/workspaceApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../features/workspace/api/workspaceApi")>()),
  members: vi.fn(),
  workspace: vi.fn(),
}));
vi.mock("../lib/apiClient", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../lib/apiClient")>()),
  restoreSession: vi.fn(),
  setAccessToken: vi.fn(),
  onSessionExpired: vi.fn(),
}));

const { restoreSession, onSessionExpired } = await import("../lib/apiClient");

const userWith = (roles: ("ADMIN" | "MEMBER" | "CLIENT")[], mode: "AGENCY" | "COMPANY" = "COMPANY") => ({
  id: "u1",
  email: "someone@firm.example",
  fullName: "Someone",
  title: null,
  avatarUrl: null,
  avatarEditable: true,
  phone: null,
  linkedinUrl: null,
  emailVerified: true,
  hasPassword: true,
  timezone: "Asia/Dubai",
  dateTime: FOLLOWING_DATE_TIME,
  locale: "en",
  platformActions: [],
  pendingInvitations: [],
  startPage: null,
  termsUpdateRequired: false,
  termsVersion: "2026-07-01",
  workspaces: [],
  workspace: {
    id: "w1",
    name: "Meridian",
    slug: "meridian",
    logoMark: "M",
    mode,
    emailDomain: "firm.example",
    joinedAt: null,
    company: null,
    roles,
  },
});

const unverifiedUser = () => ({
  id: "u1",
  email: "someone@firm.example",
  fullName: "Someone",
  title: null,
  avatarUrl: null,
  avatarEditable: true,
  phone: null,
  linkedinUrl: null,
  emailVerified: false,
  hasPassword: true,
  timezone: "Asia/Dubai",
  dateTime: FOLLOWING_DATE_TIME,
  locale: "en",
  platformActions: [],
  pendingInvitations: [],
  startPage: null,
  termsUpdateRequired: false,
  termsVersion: "2026-07-01",
  workspaces: [],
  workspace: null,
});

function Pathname() {
  const location = useLocation();
  return (
    <>
      <div data-testid="pathname">{location.pathname}</div>
      <div data-testid="from">{String((location.state as { from?: string } | null)?.from ?? "")}</div>
    </>
  );
}

const renderAt = (path: string) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <AuthProvider>
          <ToastProvider>
            <AssistantProvider>
              <AppRoutes />
              <Pathname />
            </AssistantProvider>
          </ToastProvider>
        </AuthProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );

/**
 * The hard gate. Verification is step 2 of signup, and the steps after it must not be reachable by
 * typing their URL — the API refuses /onboarding/** to an unverified session, so a user who got past
 * the router would only meet a 403 with nowhere to go.
 */
describe("routes — the verification gate", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(restoreSession).mockResolvedValue("token");
  });

  it.each(["/signup/workspace", "/signup/invite"])(
    "sends an unverified user who types %s back to the verify step",
    async (path) => {
      vi.mocked(authApi.me).mockResolvedValue(unverifiedUser());

      renderAt(path);

      await waitFor(() =>
        expect(screen.getByTestId("pathname").textContent).toBe("/signup/verify-email"),
      );
    },
  );

  it("lets a verified user with no workspace reach the organisation step", async () => {
    vi.mocked(authApi.me).mockResolvedValue({ ...unverifiedUser(), emailVerified: true });

    renderAt("/signup/workspace");

    await waitFor(() =>
      expect(screen.getByTestId("pathname").textContent).toBe("/signup/workspace"),
    );
  });

  it("sends a staff member who opens the retired invite step into the app", async () => {
    vi.mocked(projectsApi.projects).mockResolvedValue([]);
    vi.mocked(authApi.me).mockResolvedValue(userWith(["ADMIN"]));

    renderAt("/signup/invite");

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).not.toBe("/signup/invite"));
    expect(screen.getByTestId("pathname").textContent).not.toMatch(/^\/signup/);
  });
});

/**
 * The staff surfaces are guarded by the router, not only by the nav that hides them. A portal guest
 * who types /clients or /team used to be served the firm's internal screen — the API refused every
 * call it made, but the page rendered, offered an unusable create form, and reported a client count
 * the guest was never allowed to read.
 */
describe("routes — the staff guard", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(projectsApi.projects).mockResolvedValue([]);
    vi.mocked(clientsApi.clients).mockResolvedValue([]);
    vi.mocked(workspaceApi.members).mockResolvedValue([]);
  });

  it.each(["/clients", "/team", "/candidates"])("bounces a pure client who types %s", async (path) => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["CLIENT"]));

    renderAt(path);

    // waitFor, because the guards render Booting until the session restore resolves — asserting
    // straight away would read the pathname before any redirect could have happened. And an exact
    // match, because toHaveTextContent is a substring test and "/clients" contains "/".
    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/"));
    expect(screen.queryByText("Add your first business unit")).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /new business unit/i })).not.toBeInTheDocument();
  });

  // The predicate is "holds CLIENT and no staff role". Someone who is both is staff, and losing these
  // two pages for them would be the same bug pointed the other way.
  it("keeps the registry for a member who also holds CLIENT", async () => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["MEMBER", "CLIENT"]));

    renderAt("/clients");

    expect(await screen.findByText("Add your first business unit")).toBeInTheDocument();
  });

  it("keeps the roster for a member who also holds CLIENT", async () => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["MEMBER", "CLIENT"]));

    renderAt("/team");

    expect(await screen.findByText(/0 members/)).toBeInTheDocument();
  });
});

describe("routes — the nav names the registry by the workspace's mode", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(projectsApi.projects).mockResolvedValue([]);
    vi.mocked(clientsApi.clients).mockResolvedValue([]);
    vi.mocked(workspaceApi.members).mockResolvedValue([]);
  });

  it.each([
    ["COMPANY", "Business units"],
    ["AGENCY", "Clients"],
  ] as const)("a %s workspace's nav offers %s", async (mode, label) => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["ADMIN"], mode));

    renderAt("/");

    expect(await screen.findByRole("link", { name: new RegExp(`^${label}`) })).toHaveAttribute("href", "/clients");
  });
});

/**
 * Settings is two gates behind one shell. Account is the caller's own account, so a member — and a
 * portal guest, who has a name and a timezone like anyone else — must reach it; the workspace sections
 * stay admin-only. Gating the whole area on ADMIN, as it once was, left a non-admin no settings at all.
 */
describe("routes — the settings gates", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(projectsApi.projects).mockResolvedValue([]);
    vi.mocked(clientsApi.clients).mockResolvedValue([]);
    vi.mocked(workspaceApi.members).mockResolvedValue([]);
  });

  it("lands /settings on Profile, the section everyone can read", async () => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["MEMBER"]));

    renderAt("/settings");

    await waitFor(() =>
      expect(screen.getByTestId("pathname").textContent).toBe("/settings/profile"),
    );
    expect(await screen.findByText("How you appear across the workspace")).toBeInTheDocument();
  });

  it("keeps Security in Account, where a non-admin reaches it", async () => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["MEMBER"]));
    vi.mocked(authApi.listSessions).mockResolvedValue([]);

    renderAt("/settings/security");

    expect(
      await screen.findByText("Password, two-factor authentication and sessions"),
    ).toBeInTheDocument();
  });

  it("opens /settings on General for an admin the first time, and where they last were after", async () => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["ADMIN"]));
    vi.mocked(authApi.listSessions).mockResolvedValue([]);
    localStorage.removeItem("lightmove.settings.lastSection.u1");

    const first = renderAt("/settings");
    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/settings/general"));
    first.unmount();

    localStorage.setItem("lightmove.settings.lastSection.u1", "/settings/security");
    renderAt("/settings");
    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/settings/security"));
    localStorage.removeItem("lightmove.settings.lastSection.u1");
  });

  it("never opens /settings on a section the caller can no longer reach", async () => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["MEMBER"]));
    localStorage.setItem("lightmove.settings.lastSection.u1", "/settings/general");

    renderAt("/settings");

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/settings/profile"));
    localStorage.removeItem("lightmove.settings.lastSection.u1");
  });

  it("sends the old Members address to Team, the one roster", async () => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["ADMIN"]));

    renderAt("/settings/members");

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/team"));
  });

  it.each(["/settings/general", "/settings/templates", "/settings/integrations"])(
    "bounces a non-admin who types %s",
    async (path) => {
      vi.mocked(authApi.me).mockResolvedValue(userWith(["MEMBER"]));

      renderAt(path);

      await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/"));
    },
  );

  it("keeps the workspace sections for an admin", async () => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["ADMIN"]));
    vi.mocked(workspaceApi.workspace).mockResolvedValue({
      id: "w1",
      name: "Meridian",
      slug: "meridian",
      logoMark: "M",
      mode: "COMPANY" as const,
      calendarSync: "RECALL" as const,
      aiControls: { draftAssessments: false, enrichAutomatically: false },
      emailDomain: "firm.example",
      defaultRegion: "GCC",
      defaultCurrency: "USD",
      plan: "FREE",
      memberCount: 1,
      createdAt: "2026-03-14T09:00:00Z",
      persona: { summary: null, sectors: [], competitors: [], geographies: [], notes: null },
      company: null,
      dateTime: WORKSPACE_DATE_TIME,
      deletionGraceDays: 30,
      recentlyApproachedDays: 90,
    });

    renderAt("/settings/general");

    expect(await screen.findByText("Workspace identity and defaults")).toBeInTheDocument();
  });
});

/**
 * The platform console is Uncava staff's, not any workspace's: being a workspace admin does not reach it, and a
 * super admin reaches it whatever their workspace role. The template library lives in it, at /platform/templates.
 */
describe("routes — the platform gate", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(projectsApi.projects).mockResolvedValue([]);
    vi.mocked(templateAdminApi.listTemplates).mockResolvedValue([]);
  });

  const superAdmin = () => ({ ...userWith(["MEMBER"]), platformActions: ["TEMPLATE_LIBRARY_MANAGE" as const] });

  it.each(["/platform", "/platform/templates", "/platform/templates/chief-financial-officer", "/settings/template-library"])(
    "sends a workspace admin who is not Uncava staff home from %s",
    async (path) => {
      vi.mocked(authApi.me).mockResolvedValue(userWith(["ADMIN"]));

      renderAt(path);

      await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/"));
      expect(templateAdminApi.listTemplates).not.toHaveBeenCalled();
      expect(templateAdminApi.getTemplate).not.toHaveBeenCalled();
    },
  );

  it("opens the console on the template library for a super admin, in its own shell", async () => {
    vi.mocked(authApi.me).mockResolvedValue(superAdmin());

    renderAt("/platform");

    expect(await screen.findByRole("table", { name: "Templates" })).toBeInTheDocument();
    expect(screen.getByTestId("pathname").textContent).toBe("/platform/templates");
    expect(screen.getByText("Uncava platform")).toBeInTheDocument();
    expect(screen.getByText("Staff only")).toBeInTheDocument();
    expect(screen.getAllByRole("link", { name: "Templates" }).length).toBeGreaterThan(0);
    expect(screen.getAllByRole("link", { name: "Back to workspace" })[0]).toHaveAttribute("href", "/");
    // The console belongs to no workspace: no workspace menu in its header.
    expect(screen.queryByRole("button", { name: /^Workspace:/ })).not.toBeInTheDocument();
  });

  it("keeps someone who holds only the template library out of Prompts", async () => {
    vi.mocked(authApi.me).mockResolvedValue(superAdmin());

    renderAt("/platform/prompts");

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/platform/templates"));
    expect(screen.queryByRole("link", { name: "Prompts" })).not.toBeInTheDocument();
  });

  it("asks for no prompt on behalf of someone who may not open one", async () => {
    vi.mocked(authApi.me).mockResolvedValue(superAdmin());

    renderAt("/platform/prompts/candidate-scorecard-draft");

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/platform/templates"));
    expect(promptApi.getPrompt).not.toHaveBeenCalled();
  });

  it("keeps someone who holds only the template library out of Evals, and reads nothing for them", async () => {
    vi.mocked(authApi.me).mockResolvedValue(superAdmin());

    renderAt("/platform/evals");

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/platform/templates"));
    expect(screen.queryByRole("link", { name: "Evals" })).not.toBeInTheDocument();
    expect(evalApi.listDatasets).not.toHaveBeenCalled();
  });

  it("keeps someone who holds only the template library out of Variables, and reads nothing for them", async () => {
    vi.mocked(authApi.me).mockResolvedValue(superAdmin());

    renderAt("/platform/variables");

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/platform/templates"));
    expect(screen.queryByRole("link", { name: "Variables" })).not.toBeInTheDocument();
    expect(variableApi.listVariables).not.toHaveBeenCalled();
  });

  it("opens Variables for someone who may change them, from its own item in the console", async () => {
    vi.mocked(authApi.me).mockResolvedValue({ ...superAdmin(), platformActions: ["PLATFORM_SETTINGS_MANAGE" as const] });
    vi.mocked(variableApi.listVariables).mockResolvedValue([]);

    renderAt("/platform");

    expect(await screen.findByText(/Only the values listed here can be changed/)).toBeInTheDocument();
    expect(screen.getByTestId("pathname").textContent).toBe("/platform/variables");
    expect(screen.getAllByRole("link", { name: "Variables" }).length).toBeGreaterThan(0);
  });

  it("opens Evals for someone who may run them, from its own item in the console", async () => {
    vi.mocked(authApi.me).mockResolvedValue({ ...superAdmin(), platformActions: ["EVAL_RUN" as const] });
    vi.mocked(evalApi.listDatasets).mockResolvedValue([]);

    renderAt("/platform");

    expect(await screen.findByRole("table", { name: "Datasets" })).toBeInTheDocument();
    expect(screen.getByTestId("pathname").textContent).toBe("/platform/evals");
    expect(screen.getAllByRole("link", { name: "Evals" }).length).toBeGreaterThan(0);
  });

  it("names the open prompt in the console's breadcrumb, under a link back to Prompts", async () => {
    vi.mocked(authApi.me).mockResolvedValue({ ...superAdmin(), platformActions: ["PROMPT_MANAGE" as const] });
    vi.mocked(promptApi.getPrompt).mockResolvedValue(promptDetail());
    vi.mocked(promptApi.getPromptBody).mockResolvedValue({ version: 2, body: "Score each competency." });
    vi.mocked(promptApi.listAiModels).mockResolvedValue([aiModel()]);

    renderAt("/platform/prompts/candidate-scorecard-draft");

    expect(await screen.findByRole("heading", { name: "Assessment draft" })).toBeInTheDocument();
    const header = screen.getByText("Staff only").parentElement as HTMLElement;
    await waitFor(() => expect(within(header).getByText("Assessment draft")).toBeInTheDocument());
    expect(within(header).getByRole("link", { name: "Prompts" })).toHaveAttribute("href", "/platform/prompts");
  });

  it("redirects the library's old address to the console", async () => {
    vi.mocked(authApi.me).mockResolvedValue(superAdmin());

    renderAt("/settings/template-library");
    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/platform/templates"));
  });

  it("redirects a bookmarked template of the library to its place in the console", async () => {
    vi.mocked(authApi.me).mockResolvedValue(superAdmin());
    vi.mocked(templateAdminApi.getTemplate).mockReturnValue(new Promise(() => {}));

    renderAt("/settings/template-library/chief-financial-officer");

    await waitFor(() =>
      expect(screen.getByTestId("pathname").textContent).toBe("/platform/templates/chief-financial-officer"),
    );
  });

  it("no longer lists the library in a super admin's Settings", async () => {
    vi.mocked(authApi.me).mockResolvedValue({ ...superAdmin(), workspace: userWith(["ADMIN"]).workspace });
    vi.mocked(authApi.listSessions).mockResolvedValue([]);

    renderAt("/settings/security");

    expect((await screen.findAllByRole("link", { name: "Security" })).length).toBeGreaterThan(0);
    expect(screen.queryByRole("link", { name: "Template library" })).not.toBeInTheDocument();
  });
});

/**
 * Pairing the browser extension is a one-gesture flow: the panel opens /extension/connect, the page
 * mints a token and hands it over. A consultant who is signed out lands on login instead, and dropping
 * where they were headed left them on the projects list with the extension still unpaired.
 */
describe("routes — returning to where the guard interrupted", () => {
  beforeEach(() => {
    vi.mocked(restoreSession).mockResolvedValue(null);
    vi.mocked(authApi.me).mockRejectedValue(new Error("no session"));
  });

  it("remembers the extension pairing page a signed-out consultant was headed for", async () => {
    renderAt("/extension/connect");

    await waitFor(() => expect(screen.getByTestId("pathname")).toHaveTextContent("/login"));
    expect(screen.getByTestId("from")).toHaveTextContent("/extension/connect");
  });

  it("signs an AI app's visitor in by password and lands back on its consent request, not the projects list", async () => {
    const consent = "/oauth/consent?client_id=claude&redirect_uri=https%3A%2F%2Fclaude.ai%2Fcb&scope=projects%3Aread";
    vi.mocked(authApi.login).mockResolvedValue({ accessToken: "t", expiresIn: 900, user: userWith(["MEMBER"]) });
    vi.mocked(consentApi.getConsentContext).mockReturnValue(new Promise(() => {}));
    const user = userEvent.setup();
    renderAt(consent);

    await user.type(await screen.findByLabelText("Work email"), "someone@firm.example");
    await user.click(screen.getByRole("button", { name: "Continue" }));
    await user.type(await screen.findByLabelText("Password"), "a long password");
    await user.click(screen.getByRole("button", { name: "Sign in" }));

    await waitFor(() => expect(screen.getByTestId("pathname")).toHaveTextContent("/oauth/consent"));
    // The path changes on navigate; the consent form mounts and asks a tick later, which a slow CI runner shows.
    await waitFor(() =>
      expect(consentApi.getConsentContext).toHaveBeenCalledWith("claude", "https://claude.ai/cb", "projects:read"),
    );
  });
});

/**
 * Signing out is a decision to leave, not a page to come back to: the next sign-in opens the start page. An expiry is
 * the opposite, and still returns the person to the page it interrupted.
 */
describe("routes — what a sign-in returns to after the session ended", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(authApi.me).mockResolvedValue(userWith(["MEMBER"]));
    vi.mocked(projectsApi.projects).mockResolvedValue([]);
  });

  it("forgets the page the person signed out from", async () => {
    vi.mocked(authApi.logout).mockResolvedValue(undefined);
    const user = userEvent.setup();
    renderAt("/positions");
    await user.click(await screen.findByRole("button", { name: /^Account: / }));

    await user.click(await screen.findByRole("menuitem", { name: "Sign out" }));

    await waitFor(() => expect(screen.getByTestId("pathname")).toHaveTextContent("/login"));
    expect(screen.getByTestId("from")).toHaveTextContent("");
  });

  it("keeps the page an expired session interrupted", async () => {
    renderAt("/positions");
    await screen.findByRole("button", { name: /^Account: / });

    const sessionLost = vi.mocked(onSessionExpired).mock.calls.at(-1)?.[0];
    act(() => sessionLost?.());

    await waitFor(() => expect(screen.getByTestId("pathname")).toHaveTextContent("/login"));
    expect(screen.getByTestId("from")).toHaveTextContent("/positions");
  });
});

/**
 * A typo'd URL, a stale bookmark, a deleted mandate and one the caller is not seated on all used to
 * bounce silently to the positions list, leaving the four indistinguishable. They now render a screen that
 * says so — and keep the URL, so the address bar still shows what was asked for.
 */
describe("routes — the not-found screen", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(authApi.me).mockResolvedValue(userWith(["MEMBER"]));
    vi.mocked(projectsApi.projects).mockResolvedValue([]);
    vi.mocked(clientsApi.clients).mockResolvedValue([]);
    vi.mocked(workspaceApi.members).mockResolvedValue([]);
    vi.mocked(triageApi.getTriageCounts).mockResolvedValue({
      inUniverse: 0,
      shortlisted: 0,
      declined: 0,
    });
  });

  it("renders an unknown route in the app shell instead of redirecting", async () => {
    renderAt("/nowhere-in-particular");

    expect(await screen.findByText("We couldn't open that page")).toBeInTheDocument();
    expect(screen.getByTestId("pathname").textContent).toBe("/nowhere-in-particular");
    // The shell, not a bare page: the rail is how the user gets anywhere else from here.
    expect(screen.getAllByRole("link", { name: /^positions/i }).length).toBeGreaterThan(0);
  });

  it("renders a project id it cannot read, rather than the list", async () => {
    renderAt("/projects/not-a-project/strategy");

    expect(await screen.findByText("We couldn't open that position")).toBeInTheDocument();
    expect(screen.getByTestId("pathname").textContent).toBe("/projects/not-a-project/strategy");
  });

  // Neither cause may be claimed: the app cannot tell a deleted mandate from one the caller is not
  // seated on, because the server deliberately does not say.
  it("blames neither the resource nor the caller's access", async () => {
    renderAt("/projects/not-a-project");

    const body = await screen.findByText(/may have been deleted/);
    expect(body).toHaveTextContent(/may not be on its team/);
  });

  it("offers the way back to Home", async () => {
    renderAt("/nowhere-in-particular");

    await userEvent.click(await screen.findByRole("button", { name: "Go to Home" }));

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/"));
  });
});

describe("routes — an unknown address with no session", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(restoreSession).mockResolvedValue(null);
    vi.mocked(authApi.me).mockRejectedValue(new Error("no session"));
  });

  it("says the page wasn't found and offers both ways in, keeping the address", async () => {
    renderAt("/terms");

    expect(await screen.findByText("We couldn’t find that page")).toBeInTheDocument();
    expect(screen.getByTestId("pathname").textContent).toBe("/terms");
    expect(screen.getByRole("link", { name: "Sign in" })).toHaveAttribute("href", "/login");
    expect(screen.getByRole("link", { name: "Create an account" })).toHaveAttribute("href", "/signup");
  });

  it("still sends a known in-app address to sign in, remembering it", async () => {
    renderAt("/projects/p1");

    await waitFor(() => expect(screen.getByTestId("pathname")).toHaveTextContent("/login"));
    expect(screen.getByTestId("from")).toHaveTextContent("/projects/p1");
  });
});

describe("routes — single sign-on", () => {
  beforeEach(() => {
    vi.resetAllMocks();
  });

  it("opens the SSO screen to someone signed out", async () => {
    vi.mocked(restoreSession).mockResolvedValue(null);
    vi.mocked(authApi.me).mockRejectedValue(new Error("no session"));
    renderAt("/login/sso");

    expect(await screen.findByRole("heading", { name: "Sign in with SSO" })).toBeInTheDocument();
  });

  it("keeps a signed-in member off it", async () => {
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(authApi.me).mockResolvedValue(userWith(["MEMBER"]));
    vi.mocked(projectsApi.projects).mockResolvedValue([]);
    renderAt("/login/sso");

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).not.toBe("/login/sso"));
  });
});

describe("routes — changing a mistyped address on the verify step", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    sessionStorage.clear();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(authApi.me).mockResolvedValue(unverifiedUser());
  });

  it("lands on step 1 with the name kept, not on sign in", async () => {
    vi.mocked(authApi.logout).mockResolvedValue(undefined);
    renderAt("/signup/verify-email");

    await userEvent.click(await screen.findByRole("button", { name: "Change email" }));

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/signup"));
    expect(await screen.findByLabelText("Full name")).toHaveValue("Someone");
  });

  it("still gets there when the server refuses the sign-out", async () => {
    vi.mocked(authApi.logout).mockRejectedValue(new Error("503"));
    renderAt("/signup/verify-email");

    await userEvent.click(await screen.findByRole("button", { name: "Change email" }));

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/signup"));
  });
});

/** A consultant's unsaved scorecard is what they think of a candidate: it goes with the session (#927). */
describe("routes — the session ending takes this tab's unsaved scorecards", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    sessionStorage.clear();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(authApi.me).mockResolvedValue(unverifiedUser());
    sessionStorage.setItem("lm.scorecard-draft.c-1", "{}");
    sessionStorage.setItem("lm.other", "kept");
  });

  it("on sign-out, even when the server refuses it", async () => {
    vi.mocked(authApi.logout).mockRejectedValue(new Error("503"));
    renderAt("/signup/verify-email");

    await userEvent.click(await screen.findByRole("button", { name: "Change email" }));

    await waitFor(() => expect(sessionStorage.getItem("lm.scorecard-draft.c-1")).toBeNull());
    expect(sessionStorage.getItem("lm.other")).toBe("kept");
  });

  it("when a refresh finds the session gone for good", async () => {
    renderAt("/signup/verify-email");
    await screen.findByRole("button", { name: "Change email" });

    const sessionLost = vi.mocked(onSessionExpired).mock.calls.at(-1)?.[0];
    expect(sessionLost).toBeDefined();
    act(() => sessionLost?.());

    expect(sessionStorage.getItem("lm.scorecard-draft.c-1")).toBeNull();
    expect(sessionStorage.getItem("lm.other")).toBe("kept");
  });
});

/** The way back out of a position goes to the list it was opened from, and says so. */
describe("routes — back from a position", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    sessionStorage.clear();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(authApi.me).mockResolvedValue(userWith(["ADMIN"]));
    vi.mocked(clientsApi.clients).mockResolvedValue([]);
    vi.mocked(workspaceApi.members).mockResolvedValue([]);
    vi.mocked(projectsApi.projects).mockResolvedValue([
      {
        id: "p1",
        clientId: "c1",
        clientName: "Beta Client",
        clientLogoUrl: null,
        positionTitle: "CFO Search",
        stage: "DELIVERED",
        health: "OK",
        targetDate: null,
        projectType: "SEARCH",
        startDate: null,
        deliveryDate: null,
        mappingTargetDate: null,
        team: [],
        representatives: [],
        companies: 0,
        candidates: 0,
        mappedCandidates: 0,
        engagedCandidates: 0,
        mappedCompanies: 0,
        createdAt: "2026-07-13T10:00:00Z",
        archivedAt: null,
        archivedByName: null,
      },
    ]);
  });

  it("returns to Positions with its stage and search, from the rail and the crumb", async () => {
    renderAt("/positions?stage=DELIVERED&q=cfo");

    await userEvent.click((await screen.findAllByRole("link", { name: "Open CFO Search" }))[0]);

    const back = await screen.findByTitle("Back to Positions");
    expect(back).toHaveAttribute("href", "/positions?stage=DELIVERED&q=cfo");
    for (const link of screen.getAllByRole("link", { name: "Positions" })) {
      expect(link).toHaveAttribute("href", "/positions?stage=DELIVERED&q=cfo");
    }
  });

  it("sends an old All positions link to Positions, its stage and search kept", async () => {
    renderAt("/all?stage=DELIVERED&q=cfo");

    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/positions"));
    expect(await screen.findAllByText("CFO Search")).not.toHaveLength(0);
  });
});

describe("routes — a position's rail", () => {
  const position = {
    id: "p1",
    clientId: "c1",
    clientName: "Beta Client",
    clientLogoUrl: null,
    positionTitle: "CFO Search",
    stage: "DELIVERED" as const,
    health: "OK" as const,
    targetDate: null,
    projectType: "SEARCH" as const,
    startDate: null,
    deliveryDate: null,
    mappingTargetDate: null,
    team: [],
    representatives: [],
    companies: 0,
    candidates: 0,
    mappedCandidates: 0,
    engagedCandidates: 0,
    mappedCompanies: 0,
    createdAt: "2026-07-13T10:00:00Z",
    archivedAt: null,
    archivedByName: null,
  };

  beforeEach(() => {
    vi.resetAllMocks();
    localStorage.clear();
    vi.mocked(restoreSession).mockResolvedValue("token");
    vi.mocked(authApi.me).mockResolvedValue(userWith(["ADMIN"]));
    vi.mocked(clientsApi.clients).mockResolvedValue([]);
    vi.mocked(workspaceApi.members).mockResolvedValue([]);
    // The rail is under test, not Strategy's screen: an unread strategy still docks the assistant for staff.
    vi.mocked(strategyApi.getStrategy).mockRejectedValue(new Error("Strategy is not read in these tests"));
    vi.mocked(projectsApi.projects).mockResolvedValue([position]);
  });

  const rail = async () => within(await screen.findByRole("navigation", { name: "Main" }));

  it("lists In universe and Declined under Market mapping while Shortlisted is off", async () => {
    renderAt("/projects/p1/team");
    const nav = await rail();

    expect(nav.getByRole("link", { name: /In universe/ })).toBeInTheDocument();
    expect(nav.getByRole("link", { name: /Declined/ })).toBeInTheDocument();
    expect(nav.queryByRole("link", { name: /Shortlisted/ })).not.toBeInTheDocument();
  });

  it("lists each page once, Outreach under Engage and the report as Dashboard", async () => {
    renderAt("/projects/p1/team");
    const nav = await rail();

    const [, ...pages] = nav.getAllByRole("link").map((link) => link.getAttribute("title"));
    expect(pages).toEqual(["Brief", "Strategy", "In universe", "Declined", "Outreach", "Dashboard", "Team & access"]);
    expect(nav.getByText("Engage")).toBeInTheDocument();
  });

  it("leaves Engage out for a client seat, which has nothing to do there", async () => {
    vi.mocked(authApi.me).mockResolvedValue(userWith(["CLIENT"]));
    renderAt("/projects/p1/team");
    const nav = await rail();

    expect(await nav.findByRole("link", { name: "Dashboard" })).toBeInTheDocument();
    expect(nav.queryByText("Engage")).not.toBeInTheDocument();
  });

  it("docks the assistant beside Strategy alone, even while it is left open", async () => {
    localStorage.setItem(ASSISTANT_OPEN_KEY, "p1");

    renderAt("/projects/p1/strategy");
    expect(await screen.findByRole("complementary", { name: "Uncava Assistant" })).toBeInTheDocument();

    await userEvent.click((await rail()).getByRole("link", { name: "Team & access" }));
    await waitFor(() => expect(screen.getByTestId("pathname").textContent).toBe("/projects/p1/team"));
    expect(screen.queryByRole("complementary", { name: "Uncava Assistant" })).not.toBeInTheDocument();

    await userEvent.click((await rail()).getByRole("link", { name: "Strategy" }));
    expect(await screen.findByRole("complementary", { name: "Uncava Assistant" })).toBeInTheDocument();
  });

  it("marks Outreach inside the sequence editor", async () => {
    renderAt("/projects/p1/outreach/sequences/s1");
    const nav = await rail();

    expect(await nav.findByRole("link", { name: "Outreach" })).toHaveAttribute("aria-current", "page");
  });
});
