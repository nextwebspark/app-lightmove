import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { describe, expect, it } from "vitest";
import type { ConsentRoleOption } from "../../lib/consentChoice";
import { RolePicker } from "./RolePicker";

const role = (projectId: string, title: string, closed = false): ConsentRoleOption => ({
  projectId,
  title,
  detail: closed ? null : "Shortlist",
  closed,
});

const ROLES = Array.from({ length: 9 }, (_, index) =>
  role(`p${index + 1}`, index < 2 ? `Head of Treasury ${index + 1}` : `Group CFO ${index + 1}`),
);

function Harness({ held = [] as string[] }) {
  const [ticked, setTicked] = useState<string[]>([]);
  return (
    <>
      <RolePicker roles={ROLES} held={held} ticked={ticked} onTicked={setTicked} hiddenCount={0} error={null} />
      <output data-testid="ticked">{ticked.join(",")}</output>
    </>
  );
}

describe("RolePicker", () => {
  it("offers a search past 8 roles, and Select all ticks only the roles in view", async () => {
    render(<Harness held={["p9"]} />);
    await userEvent.type(screen.getByRole("searchbox", { name: "Find a role" }), "Treasury");
    expect(screen.getAllByRole("checkbox")).toHaveLength(2);
    await userEvent.click(screen.getByRole("button", { name: "Select all" }));
    expect(screen.getByTestId("ticked")).toHaveTextContent(/^p1,p2$/);
    expect(screen.getByText(/3 of 9/)).toBeInTheDocument();
  });

  it("Clear unticks only the roles in view, keeping the ones a filter hides", async () => {
    render(<Harness />);
    await userEvent.click(screen.getByRole("checkbox", { name: /Group CFO 3/ }));
    await userEvent.type(screen.getByRole("searchbox", { name: "Find a role" }), "Treasury");
    await userEvent.click(screen.getByRole("button", { name: "Select all" }));
    expect(screen.getByTestId("ticked")).toHaveTextContent("p3,p1,p2");
    await userEvent.click(screen.getByRole("button", { name: "Clear" }));
    expect(screen.getByTestId("ticked")).toHaveTextContent(/^p3$/);
  });

  it("says when no role matches", async () => {
    render(<Harness />);
    await userEvent.type(screen.getByRole("searchbox", { name: "Find a role" }), "Chair");
    expect(screen.getByText(/No role matches/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Select all" })).not.toBeInTheDocument();
  });
});
