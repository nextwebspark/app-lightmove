import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import * as pipelineApi from "../../workspace/api/pipelineApi";
import type { PipelineCatalog } from "../../workspace/api/types";
import type { ProposedChange } from "../api/types";
import { AssistantChangesCard } from "./AssistantChangesCard";
import { AssistantHandoffCard } from "./AssistantHandoffCard";

const CATALOG: PipelineCatalog = {
  stages: [
    {
      id: "g1",
      key: "engaged",
      label: "Engaged",
      colour: "accent",
      position: 0,
      system: true,
      retired: false,
      statuses: [
        { id: "s-c", key: "contacted", label: "Awaiting reply", colour: "accent", position: 0, isDefault: false,
          system: true, outOfProcess: false, retired: false },
        { id: "s-ni", key: "notInterested", label: "Not interested", colour: "red", position: 1, isDefault: false,
          system: true, outOfProcess: true, retired: false },
      ],
    },
  ],
};

vi.mock("../../workspace/lib/usePipelineCatalog", () => ({
  usePipelineCatalog: () => ({ catalog: CATALOG, isLoaded: true }),
}));
vi.mock("../../workspace/api/pipelineApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../workspace/api/pipelineApi")>()),
  exitReasons: vi.fn(),
}));

const CHANGES: ProposedChange[] = [
  { capability: "candidates.change_status", targetId: "c1", targetName: "Layla Haddad", value: "notInterested", summary: "Change Layla Haddad's status to Not interested" },
  { capability: "candidates.change_status", targetId: "c2", targetName: "Omar Khalil", value: "contacted", summary: "Change Omar Khalil's status to Awaiting reply" },
  { capability: "companies.move_stage", targetId: "t1", targetName: "ACWA Power", value: "shortlisted", summary: "Move ACWA Power to Shortlisted" },
];

function renderCard(props: Partial<Parameters<typeof AssistantChangesCard>[0]> = {}, reasonsArrive = true) {
  vi.mocked(pipelineApi.exitReasons).mockImplementation(() =>
    reasonsArrive
      ? Promise.resolve({
          reasons: [{ id: "r1", key: "notInterested", label: "Not interested in the role", requiresNote: false,
            position: 0, retired: false, statusIds: ["s-ni"] }],
        })
      : new Promise(() => {}),
  );
  const onConfirm = vi.fn();
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AssistantChangesCard changes={CHANGES} outcome={null} confirming={false} onConfirm={onConfirm} {...props} />
    </QueryClientProvider>,
  );
  return onConfirm;
}

describe("AssistantChangesCard", () => {
  it("changes nothing until a way out has its reason, then confirms the ticked changes with it", async () => {
    const onConfirm = renderCard();

    expect(screen.getByText("Nothing has changed yet")).toBeInTheDocument();
    const reason = await screen.findByRole("combobox", { name: "Reason for Layla Haddad" });
    expect(screen.getByText("A way out needs its reason")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Confirm" })).toBeDisabled();

    await userEvent.selectOptions(reason, "r1");
    await userEvent.type(screen.getByRole("textbox", { name: "Note for Layla Haddad" }), "Staying put");
    await userEvent.click(screen.getByRole("checkbox", { name: /Omar Khalil/ }));
    expect(screen.getByText("Confirm 2 changes, made as you")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Confirm" }));

    expect(onConfirm).toHaveBeenCalledWith([{ index: 0, reasonId: "r1", note: "Staying put" }, { index: 2 }]);
  });

  it("keeps Confirm off while the reasons a way out takes are still being read", async () => {
    renderCard({}, false);

    expect(await screen.findByText("Reading the reasons a way out takes…")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Confirm" })).toBeDisabled();
  });

  it("shows what was made, what was refused and why, and what was never confirmed", () => {
    renderCard({
      outcome: {
        complete: true,
        results: [
          { index: 0, applied: true, refusedCode: null },
          { index: 2, applied: false, refusedCode: "NOT_FOUND" },
        ],
      },
    });

    const made = screen.getByRole("region", { name: "Changes made" });
    expect(within(made).getByText("1 change made, 1 could not be made")).toBeInTheDocument();
    expect(within(made).getByText("Not confirmed")).toBeInTheDocument();
    expect(within(made).queryByRole("button", { name: "Confirm" })).not.toBeInTheDocument();
  });
});

describe("AssistantHandoffCard", () => {
  const path = "/projects/p1/pipeline?candidate=c1&section=outreach";

  it("follows the server's absolute address inside the app, under the server's label", () => {
    render(
      <MemoryRouter>
        <AssistantHandoffCard
          handoff={{ action: "send_email", label: "Email the executive from Uncava", url: `${window.location.origin}${path}` }}
        />
      </MemoryRouter>,
    );

    expect(screen.getByRole("link", { name: /Email the executive from Uncava/ })).toHaveAttribute("href", path);
  });

  it("draws no link to another origin", () => {
    render(
      <MemoryRouter>
        <AssistantHandoffCard
          handoff={{ action: "send_email", label: "Email the executive from Uncava", url: `https://elsewhere.example${path}` }}
        />
      </MemoryRouter>,
    );

    expect(screen.queryByRole("link")).not.toBeInTheDocument();
  });
});
