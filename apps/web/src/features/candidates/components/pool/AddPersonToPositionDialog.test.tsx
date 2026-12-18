import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../../components/ui/Toast";
import type { WorkspaceRole } from "../../../auth/api/types";
import * as projectsApi from "../../../projects/api/projectsApi";
import type { Project, TeamMember } from "../../../projects/api/types";
import * as poolApi from "../../api/poolApi";
import type { PersonRecord } from "../../api/types";
import { AddPersonToPositionDialog } from "./AddToPositionDialog";

const viewer: { roles: WorkspaceRole[] } = { roles: ["MEMBER"] };

vi.mock("../../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: { id: "u1", workspace: { roles: viewer.roles, mode: "COMPANY" } } }),
}));
vi.mock("../../../projects/api/projectsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof projectsApi>()),
  projects: vi.fn(),
}));
vi.mock("../../api/poolApi", async (importOriginal) => ({
  ...(await importOriginal<typeof poolApi>()),
  addToPosition: vi.fn(),
}));

const seat = (projectRoles: TeamMember["projectRoles"]): TeamMember => ({
  memberId: "m1",
  userId: "u1",
  fullName: "Sara Ahmed",
  avatarUrl: null,
  workspaceRoles: viewer.roles,
  projectRoles,
});

const position = (id: string, positionTitle: string, overrides: Partial<Project> = {}): Project => ({
  id,
  clientId: "c1",
  clientName: "Northwind",
  clientLogoUrl: null,
  positionTitle,
  stage: "MAPPING",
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
  createdAt: "2026-07-01T00:00:00Z",
  archivedAt: null,
  archivedByName: null,
  ...overrides,
});

const POSITIONS = [
  position("cfo", "Chief Financial Officer", { team: [seat(["LEAD"])] }),
  position("bd", "Business development", { team: [seat(["RESEARCHER"])] }),
  position("coo", "Chief Operating Officer"),
  position("chair", "Chair of the Board", { team: [seat(["CLIENT"])] }),
  position("old", "Head of Treasury", { team: [seat(["LEAD"])], archivedAt: "2026-10-01T00:00:00Z" }),
];

const layla = {
  personId: "person-1",
  fullName: "Layla Haddad",
  positions: [{ projectId: "cfo", candidateId: "cand-1" }],
  privacy: { standing: null },
} as unknown as PersonRecord;

const aQueryClient = () => new QueryClient({ defaultOptions: { queries: { retry: false } } });

const renderDialog = (onClose = vi.fn(), queryClient = aQueryClient()) =>
  render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <AddPersonToPositionDialog person={layla} onClose={onClose} />
      </ToastProvider>
    </QueryClientProvider>,
  );

const offered = async () => {
  const group = await screen.findByRole("radiogroup", { name: "Position" });
  return (await within(group).findAllByRole("radio")).map((radio) => radio.textContent);
};

describe("AddPersonToPositionDialog", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    viewer.roles = ["MEMBER"];
    vi.mocked(projectsApi.projects).mockResolvedValue(POSITIONS);
  });

  it("offers a member only the live positions they hold a staff seat on", async () => {
    renderDialog();

    expect(await offered()).toEqual([
      expect.stringContaining("Chief Financial Officer"),
      expect.stringContaining("Business development"),
    ]);
    expect(screen.getByRole("radio", { name: /Chief Financial Officer/ })).toHaveTextContent("Already in it");
  });

  it("offers an admin every live position, and none that is archived", async () => {
    viewer.roles = ["ADMIN"];
    renderDialog();

    expect(await offered()).toEqual([
      expect.stringContaining("Chief Financial Officer"),
      expect.stringContaining("Business development"),
      expect.stringContaining("Chief Operating Officer"),
      expect.stringContaining("Chair of the Board"),
    ]);
  });

  it("adds the person to the position picked, and closes", async () => {
    vi.mocked(poolApi.addToPosition).mockResolvedValue({ added: 1, alreadyIn: 0, suppressed: 0, restricted: 0 });
    const onClose = vi.fn();
    renderDialog(onClose);

    await userEvent.click(await screen.findByRole("radio", { name: /Business development/ }));
    await userEvent.click(screen.getByRole("button", { name: "Add 1 person" }));

    expect(poolApi.addToPosition).toHaveBeenCalledWith("bd", ["person-1"]);
    expect(await screen.findByText("Added Layla Haddad to Business development")).toBeInTheDocument();
    expect(onClose).toHaveBeenCalled();
  });

  it("says so when the viewer works on no position", async () => {
    vi.mocked(projectsApi.projects).mockResolvedValue([POSITIONS[2]]);
    const queryClient = aQueryClient();
    queryClient.setQueryData(projectsApi.PROJECTS_KEY, [POSITIONS[2]]);
    renderDialog(vi.fn(), queryClient);

    expect(await screen.findByRole("dialog", { name: "Add Layla Haddad to a position" })).toBeInTheDocument();
    expect(screen.getByText(/not on any/i)).toBeInTheDocument();
    expect(screen.queryByRole("radio")).toBeNull();
  });
});
