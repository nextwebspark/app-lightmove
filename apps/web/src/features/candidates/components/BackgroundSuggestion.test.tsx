import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui/Toast";
import * as contactLookupApi from "../../contactlookup/api/contactLookupApi";
import * as candidatesApi from "../api/candidatesApi";
import type { Candidate } from "../api/types";
import { CandidateDrawer } from "./CandidateDrawer";

vi.mock("../api/candidatesApi", async (importOriginal) => ({
  ...(await importOriginal<typeof candidatesApi>()),
  getCandidate: vi.fn(),
  suggestBackground: vi.fn(),
  updateCandidate: vi.fn(),
}));

vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({
    user: { id: "u1", fullName: "Yara Haddad", avatarUrl: null, workspace: { roles: ["ADMIN"], mode: "COMPANY" } },
  }),
}));

vi.mock("../../tasks/api/tasksApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../tasks/api/tasksApi")>()),
  getCandidateTasks: async () => ({ open: [], done: [], doneCount: 0 }),
}));

vi.mock("../../projects/api/projectsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../projects/api/projectsApi")>()),
  projects: async () => [],
}));

vi.mock("../../contactlookup/api/contactLookupApi", async (importOriginal) => ({
  ...(await importOriginal<typeof contactLookupApi>()),
  getContactLookupConfig: vi.fn(),
}));

const yasmin: Candidate = {
  id: "c1",
  triageCompanyId: "co1",
  companyName: "Al Rawabi Dairy",
  fullName: "Yasmin El-Sayed",
  title: "VP Finance",
  seniority: "N-1",
  status: "interested",
  linkedinUrl: null,
  locationCountry: "UAE",
  locationCity: "Dubai",
  nationality: "Egyptian",
  gender: "female",
  yearsExperience: 18,
  aiInferredFields: [],
  summary: null,
  personId: "person-1",
  linkedinUrlLocked: false,
  compensation: {
    currency: "AED",
    baseSalary: 420000,
    bonus: null,
    allowances: null,
    longTermIncentive: null,
    noticePeriod: "3 months",
    allowanceLines: [],
    longTermIncentiveTypes: [],
    expectations: null,
  },
  career: [{ company: "Regional Foods Co.", title: "Finance Director", period: "2017–2021" }],
  languages: ["English", "Arabic"],
  education: [],
  skills: [],
  source: "manual",
  sourceUrl: null,
  customFields: {},
  addedAt: "2026-08-02T09:00:00Z",
  enrichedAt: null,
  contacts: {
    emails: [
      {
        address: "yasmin@example.com",
        kind: null,
        verified: false,
        status: null,
        source: "manual",
        foundAt: "2026-08-02T09:00:00Z",
      },
    ],
    phones: [],
    emailsLookedUpAt: null,
    phonesLookedUpAt: null,
    source: null,
  },
};

let client: QueryClient;

/** The drawer has read the executive, so an absence asserted next is the answer and not the first render. */
const drawerSettled = async () => {
  expect(await screen.findByText("Yasmin El-Sayed", { selector: "h2" })).toBeInTheDocument();
  await waitFor(() => expect(candidatesApi.getCandidate).toHaveBeenCalled());
};

const renderDrawer = (canWrite = true, candidate: Candidate = yasmin, onSaved = () => {}) =>
  render(
    <MemoryRouter>
    <QueryClientProvider client={client}>
      <ToastProvider>
        <CandidateDrawer
          open
          projectId="p1"
          candidate={candidate}
          company={null}
          customColumns={[]}
          canWrite={canWrite}
          onClose={() => {}}
          onSaved={onSaved}
        />
      </ToastProvider>
    </QueryClientProvider>
    </MemoryRouter>,
  );

/**
 * The Background section's AI: Suggest with AI in its header while years or seniority is still missing. It never
 * proposes a nationality or a gender (#1468), and a client seat is never offered it.
 */
describe("Background AI", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    vi.mocked(candidatesApi.getCandidate).mockResolvedValue(yasmin);
    vi.mocked(contactLookupApi.getContactLookupConfig).mockResolvedValue({ enabled: false });
  });

  it("offers Suggest with AI while background is missing, and hands back what it filled", async () => {
    const user = userEvent.setup();
    const missing: Candidate = { ...yasmin, yearsExperience: null };
    const filled: Candidate = { ...missing, yearsExperience: 18, aiInferredFields: ["yearsExperience"] };
    vi.mocked(candidatesApi.getCandidate).mockResolvedValue(missing);
    vi.mocked(candidatesApi.suggestBackground).mockResolvedValue(filled);
    const onSaved = vi.fn();
    renderDrawer(true, missing, onSaved);

    await user.click(await screen.findByRole("button", { name: "Suggest with AI" }));

    await waitFor(() => expect(candidatesApi.suggestBackground).toHaveBeenCalledWith("p1", "c1"));
    await waitFor(() => expect(onSaved).toHaveBeenCalledWith(filled));
  });

  it("offers nothing once years and seniority are recorded, though nationality and gender are not", async () => {
    const demographicsMissing: Candidate = { ...yasmin, nationality: null, gender: null };
    vi.mocked(candidatesApi.getCandidate).mockResolvedValue(demographicsMissing);
    renderDrawer(true, demographicsMissing);

    await drawerSettled();
    expect(screen.queryByRole("button", { name: "Suggest with AI" })).not.toBeInTheDocument();
  });

  it("holds the Background pencil while the AI writes, so its form cannot save over the answer", async () => {
    const missing: Candidate = { ...yasmin, seniority: null };
    vi.mocked(candidatesApi.getCandidate).mockResolvedValue(missing);
    vi.mocked(candidatesApi.suggestBackground).mockReturnValue(new Promise(() => {}));
    renderDrawer(true, missing);

    await userEvent.click(await screen.findByRole("button", { name: "Suggest with AI" }));

    expect(await screen.findByRole("button", { name: "Edit background" })).toBeDisabled();
  });

  it("offers a client seat no AI", async () => {
    renderDrawer(false, { ...yasmin, yearsExperience: null });

    await drawerSettled();
    expect(screen.queryByRole("button", { name: "Suggest with AI" })).not.toBeInTheDocument();
  });
});
