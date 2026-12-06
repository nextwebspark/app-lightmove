import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiRequestError } from "../../../lib/apiClient";
import { formatInstantDate } from "../../../lib/datetime";
import * as privacyPageApi from "../api/privacyPageApi";
import type { PrivacyPage, PrivacyPageConsent } from "../api/privacyPageApi";
import PrivacyLinkPage from "./PrivacyLinkPage";

vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: null, loading: false }),
}));

vi.mock("../api/privacyPageApi", async (importOriginal) => ({
  ...(await importOriginal<typeof privacyPageApi>()),
  getPrivacyPage: vi.fn(),
  answerChoice: vi.fn(),
}));

const KEEP: PrivacyPageConsent = {
  id: "keep-1",
  purpose: "keep_on_file",
  status: "requested",
  open: true,
  wording: "We would keep your details on file for 24 months and contact you about other roles that may suit you.",
  validUntil: null,
  answeredAt: null,
  keepOnFileMonths: 24,
  answer: null,
  roleTitle: null,
  clientName: null,
};

const ROLE: PrivacyPageConsent = {
  ...KEEP,
  id: "role-1",
  purpose: "mandate",
  wording: "We would consider you for a Chief Financial Officer role and share your profile with a client for it.",
  keepOnFileMonths: null,
  roleTitle: "Chief Financial Officer",
};

const REQUEST: PrivacyPage = {
  expired: false,
  controllerName: "Meridian Search Partners FZ-LLC",
  privacyContactEmail: "privacy@meridian.example",
  noticeUrl: "https://meridian.example/privacy",
  lawfulBasis: "legitimate_interest",
  source: "extension",
  heldSince: "2026-04-14T10:12:00Z",
  categories: ["name_and_role"],
  expiresAt: "2027-01-05T10:00:00Z",
  purpose: "consent",
  consents: [KEEP, ROLE],
  ask: "position",
  choices: ["all_roles", "this_role", "declined"],
  choice: null,
};

const ENDS_ON = "2027-01-05T10:00:00Z";

const REMINDER: PrivacyPage = {
  ...REQUEST,
  ask: "renewal",
  choices: ["all_roles", "none"],
  consents: [{ ...KEEP, status: "given", validUntil: ENDS_ON, answeredAt: "2025-01-05T10:00:00Z" }],
};

const MANAGE: PrivacyPage = {
  ...REQUEST,
  purpose: "manage",
  expiresAt: "2028-12-06T10:00:00Z",
  choice: "all_roles",
  choices: ["this_role", "declined"],
  consents: [
    { ...KEEP, status: "given", open: false, answeredAt: "2026-12-06T10:00:00Z", validUntil: "2028-12-06T10:00:00Z" },
    { ...ROLE, status: "given", open: false, answeredAt: "2026-12-06T10:00:00Z" },
  ],
};

function renderPage(path = "/privacy/the-token") {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <Routes>
          <Route path="/privacy/:token" element={<PrivacyLinkPage />} />
        </Routes>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

function buttonNamesIn(group: HTMLElement): string[] {
  return within(group)
    .getAllByRole("button")
    .map((button) => button.textContent ?? "");
}

describe("a consent request's page", () => {
  beforeEach(() => vi.clearAllMocks());

  it("offers the three answers as equals, none picked, and records nothing on opening", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage).mockResolvedValue(REQUEST);
    renderPage();

    expect(
      await screen.findByRole("heading", { name: "May we consider you for a Chief Financial Officer role?" }),
    ).toBeInTheDocument();
    expect(screen.getByText("Consent request")).toBeInTheDocument();
    const answers = screen.getByRole("group", { name: "Your answer" });
    expect(buttonNamesIn(answers)).toEqual([
      "Yes – this role and future roles",
      "Yes – this role only",
      "No – please don't contact me",
    ]);
    const looks = new Set(within(answers).getAllByRole("button").map((button) => button.className));
    expect(looks.size).toBe(1);
    expect(screen.queryByRole("button", { name: "Confirm" })).not.toBeInTheDocument();
    expect(privacyPageApi.answerChoice).not.toHaveBeenCalled();
  });

  it("opens on the answer the email named and records it only once confirmed", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage)
      .mockResolvedValueOnce(REQUEST)
      .mockResolvedValue({
        ...REQUEST,
        choice: "declined",
        consents: [
          { ...KEEP, status: "declined", open: false, answeredAt: "2026-12-06T10:00:00Z", answer: "declined" },
          { ...ROLE, status: "declined", open: false, answeredAt: "2026-12-06T10:00:00Z", answer: "declined" },
        ],
      });
    vi.mocked(privacyPageApi.answerChoice).mockResolvedValue(undefined);
    const user = userEvent.setup();
    renderPage("/privacy/the-token?answer=declined");

    expect(
      await screen.findByRole("heading", { name: "You chose: No – please don't contact me" }),
    ).toBeInTheDocument();
    expect(screen.getByText(/won't contact you again, about this role or any other/)).toBeInTheDocument();
    expect(privacyPageApi.answerChoice).not.toHaveBeenCalled();

    await user.click(screen.getByRole("button", { name: "Confirm" }));

    expect(await screen.findByRole("heading", { name: "You won't hear from us again" })).toBeInTheDocument();
    expect(privacyPageApi.answerChoice).toHaveBeenCalledWith("the-token", "declined");
    expect(screen.getByText(`Recorded ${formatInstantDate("2026-12-06T10:00:00Z")}`)).toBeInTheDocument();
    expect(screen.queryByText(/emailed you/)).not.toBeInTheDocument();
  });

  it("shows the other answers on Change my answer, and confirms the one chosen instead", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage)
      .mockResolvedValueOnce(REQUEST)
      .mockResolvedValue({
        ...REQUEST,
        choice: "this_role",
        consents: [KEEP, { ...ROLE, status: "given", open: false, answer: "given" }],
      });
    vi.mocked(privacyPageApi.answerChoice).mockResolvedValue(undefined);
    const user = userEvent.setup();
    renderPage("/privacy/the-token?answer=all_roles");

    expect(
      await screen.findByRole("heading", { name: "You chose: Yes – this role and future roles" }),
    ).toBeInTheDocument();
    expect(screen.getByText(/for 24 months, until /)).toBeInTheDocument();
    expect(screen.queryByRole("group", { name: "Choose something else" })).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Change my answer" }));
    const others = screen.getByRole("group", { name: "Choose something else" });
    expect(buttonNamesIn(others)).toEqual(["Yes – this role only", "No – please don't contact me"]);
    await user.click(within(others).getByRole("button", { name: "Yes – this role only" }));

    expect(screen.getByRole("heading", { name: "You chose: Yes – this role only" })).toBeInTheDocument();
    expect(screen.queryByRole("group", { name: "Choose something else" })).not.toBeInTheDocument();
    expect(privacyPageApi.answerChoice).not.toHaveBeenCalled();
    await user.click(screen.getByRole("button", { name: "Confirm" }));

    expect(await screen.findByRole("heading", { name: "Thank you, your answer is saved" })).toBeInTheDocument();
    expect(privacyPageApi.answerChoice).toHaveBeenCalledTimes(1);
    expect(privacyPageApi.answerChoice).toHaveBeenCalledWith("the-token", "this_role");
    expect(screen.getByText("While the search is open, and 12 months after")).toBeInTheDocument();
  });

  it("offers a request about future roles yes or no, and ignores an answer it never offered", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage).mockResolvedValue({
      ...REQUEST,
      ask: "future_roles",
      choices: ["all_roles", "declined"],
      consents: [KEEP],
    });
    renderPage("/privacy/the-token?answer=this_role");

    expect(
      await screen.findByRole("heading", { name: "May we keep your details for future roles?" }),
    ).toBeInTheDocument();
    expect(buttonNamesIn(screen.getByRole("group", { name: "Your answer" }))).toEqual([
      "Yes – keep me for future roles",
      "No – please don't contact me",
    ]);
  });

  it("shows the answer already confirmed when the link is opened again, whatever the link names", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage).mockResolvedValue({
      ...REQUEST,
      choice: "all_roles",
      consents: [
        { ...KEEP, status: "given", open: false, answer: "given", validUntil: "2028-12-06T10:00:00Z" },
        { ...ROLE, status: "given", open: false, answer: "given" },
      ],
    });
    renderPage("/privacy/the-token?answer=declined");

    expect(await screen.findByRole("heading", { name: "Thank you, your answer is saved" })).toBeInTheDocument();
    expect(screen.getByText("Yes – this role and future roles")).toBeInTheDocument();
    expect(screen.getByText(`Until ${formatInstantDate("2028-12-06T10:00:00Z")}`)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Confirm" })).not.toBeInTheDocument();
    expect(privacyPageApi.answerChoice).not.toHaveBeenCalled();
  });

  it("says a request nobody answered has closed", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage).mockResolvedValue({
      ...REQUEST,
      consents: [
        { ...KEEP, open: false },
        { ...ROLE, open: false },
      ],
    });
    renderPage("/privacy/the-token?answer=all_roles");

    expect(await screen.findByRole("heading", { name: "This request has closed" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Confirm" })).not.toBeInTheDocument();
  });

  it("says in the person's own terms why a yes is refused after they objected", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage).mockResolvedValue(REQUEST);
    vi.mocked(privacyPageApi.answerChoice).mockRejectedValue(
      new ApiRequestError({ code: "PERSON_OBJECTION_HELD", detail: "Objected", status: 409, correlationId: "c1" }),
    );
    const user = userEvent.setup();
    renderPage("/privacy/the-token?answer=all_roles");

    await user.click(await screen.findByRole("button", { name: "Confirm" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Meridian Search Partners FZ-LLC has recorded that you don't want to be contacted",
    );
    expect(screen.queryByText(/An admin can lift/)).not.toBeInTheDocument();
  });
});

describe("a reminder's page", () => {
  beforeEach(() => vi.clearAllMocks());

  it("offers Yes, keep me and Let it end as equals", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage).mockResolvedValue(REMINDER);
    renderPage();

    expect(
      await screen.findByRole("heading", {
        name: `Your consent to keep your details ends on ${formatInstantDate(ENDS_ON)}`,
      }),
    ).toBeInTheDocument();
    expect(screen.getByText("Consent reminder")).toBeInTheDocument();
    const answers = screen.getByRole("group", { name: "Your answer" });
    expect(buttonNamesIn(answers)).toEqual(["Yes, keep me", "Let it end"]);
    expect(new Set(within(answers).getAllByRole("button").map((button) => button.className)).size).toBe(1);
  });

  it("lets the consent end once confirmed, and says so when the link is opened again", async () => {
    const ended: PrivacyPage = { ...REMINDER, consents: [{ ...REMINDER.consents[0], open: false }] };
    vi.mocked(privacyPageApi.getPrivacyPage).mockResolvedValueOnce(REMINDER).mockResolvedValue(ended);
    vi.mocked(privacyPageApi.answerChoice).mockResolvedValue(undefined);
    const user = userEvent.setup();
    const { unmount } = renderPage("/privacy/the-token?answer=none");

    expect(await screen.findByRole("heading", { name: "You chose: Let it end" })).toBeInTheDocument();
    const meaning = `Your consent ends on ${formatInstantDate(ENDS_ON)}, and nothing else changes.`;
    expect(screen.getByText(meaning, { exact: false })).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Change my answer" }));
    expect(buttonNamesIn(screen.getByRole("group", { name: "Choose something else" }))).toEqual(["Yes, keep me"]);
    await user.click(screen.getByRole("button", { name: "Confirm" }));

    const endedTitle = `Your consent will end on ${formatInstantDate(ENDS_ON)}`;
    expect(await screen.findByRole("heading", { name: endedTitle })).toBeInTheDocument();
    expect(privacyPageApi.answerChoice).toHaveBeenCalledWith("the-token", "none");
    unmount();

    renderPage();
    expect(await screen.findByRole("heading", { name: endedTitle })).toBeInTheDocument();
  });
});

describe("a manage link's page", () => {
  beforeEach(() => vi.clearAllMocks());

  it("shows the answer in force and narrows it to this role only once confirmed", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage).mockResolvedValue(MANAGE);
    vi.mocked(privacyPageApi.answerChoice).mockResolvedValue(undefined);
    const user = userEvent.setup();
    renderPage();

    expect(await screen.findByRole("heading", { name: "Your answer" })).toBeInTheDocument();
    expect(screen.getByText("Yes – this role and future roles")).toBeInTheDocument();
    expect(
      screen.getByText(
        `Given on ${formatInstantDate("2026-12-06T10:00:00Z")} · until ${formatInstantDate("2028-12-06T10:00:00Z")}`,
      ),
    ).toBeInTheDocument();
    const changes = screen.getByRole("group", { name: "Change your answer" });
    expect(buttonNamesIn(changes)).toEqual(["Yes – this role only", "No – please don't contact me"]);

    await user.click(within(changes).getByRole("button", { name: "Yes – this role only" }));
    expect(screen.getByRole("heading", { name: "Change your answer to this role only?" })).toBeInTheDocument();
    expect(screen.getByText(/consider you for the Chief Financial Officer role/)).toBeInTheDocument();
    expect(privacyPageApi.answerChoice).not.toHaveBeenCalled();
    await user.click(screen.getByRole("button", { name: "Confirm" }));

    expect(await screen.findByRole("heading", { name: "Your answer is now this role only" })).toBeInTheDocument();
    expect(privacyPageApi.answerChoice).toHaveBeenCalledWith("the-token", "this_role");
  });

  it("asks once more before a no, and Back changes nothing", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage).mockResolvedValue(MANAGE);
    vi.mocked(privacyPageApi.answerChoice).mockResolvedValue(undefined);
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole("button", { name: "No – please don't contact me" }));
    expect(screen.getByRole("heading", { name: "Change your answer to No?" })).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Back" }));
    expect(screen.getByRole("heading", { name: "Your answer" })).toBeInTheDocument();
    expect(privacyPageApi.answerChoice).not.toHaveBeenCalled();

    await user.click(screen.getByRole("button", { name: "No – please don't contact me" }));
    await user.click(screen.getByRole("button", { name: "Confirm" }));

    expect(await screen.findByRole("heading", { name: "You won't hear from us again" })).toBeInTheDocument();
    expect(privacyPageApi.answerChoice).toHaveBeenCalledWith("the-token", "declined");
    expect(screen.queryByText(/emailed you/)).not.toBeInTheDocument();
  });

  it("says nothing is in force once nothing is", async () => {
    vi.mocked(privacyPageApi.getPrivacyPage).mockResolvedValue({
      ...MANAGE,
      ask: null,
      choice: null,
      choices: [],
      consents: [],
    });
    renderPage();

    expect(await screen.findByText("Nothing you agreed to is in force.")).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "Your answer" })).toBeInTheDocument();
    expect(screen.queryByRole("group", { name: "Change your answer" })).not.toBeInTheDocument();
  });
});
