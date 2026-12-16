import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui/Toast";
import { ApiRequestError } from "../../../lib/apiClient";
import { editorOf } from "../../../test/noteEditor";
import type { PersonNote } from "../api/types";
import { useNoteCardActions } from "../lib/useNoteCardActions";
import { NoteCard, type NoteCardActions } from "./NoteParts";

const noAnswer: PersonNote = {
  id: "n1",
  kind: "call",
  body: "",
  format: "markdown",
  pinned: false,
  projectId: "p1",
  projectTitle: "Group CFO",
  authorUserId: "u1",
  authorName: "Yara Haddad",
  authorAvatarUrl: null,
  createdAt: "2026-11-16T09:30:00Z",
  editedAt: null,
  editedByName: null,
  editable: true,
  outcome: "no_answer",
};

function renderCard(note: PersonNote, takesOutcome = true) {
  const actions: NoteCardActions = { onPin: vi.fn(), onRevise: vi.fn(), onRemove: vi.fn(), busy: false };
  render(
    <ul>
      <NoteCard note={note} actions={actions} takesOutcome={takesOutcome} />
    </ul>,
  );
  return actions;
}

describe("a logged call's card", () => {
  it("shows how the call went, and draws no empty words under it", () => {
    renderCard(noAnswer);

    expect(screen.getByText("No answer")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Read the whole note/ })).not.toBeInTheDocument();
  });

  it("reads as one line on a timeline when only the outcome was logged, its actions behind ⋯", async () => {
    const actions: NoteCardActions = { onPin: vi.fn(), onRevise: vi.fn(), onRemove: vi.fn(), busy: false };
    render(
      <ul>
        <NoteCard note={noAnswer} actions={actions} takesOutcome namesPosition={false} lead={{ mark: null, heading: "Call" }} />
      </ul>,
    );

    expect(screen.getByText("· No answer")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Edit" })).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Note options" }));
    await userEvent.click(screen.getByRole("menuitem", { name: "Pin" }));

    expect(actions.onPin).toHaveBeenCalled();
  });

  it("changes a mis-tapped outcome in an edit, sending only the outcome", async () => {
    const actions = renderCard(noAnswer);

    await userEvent.click(screen.getByRole("button", { name: "Edit" }));
    await userEvent.click(screen.getByRole("radio", { name: "Connected" }));
    await userEvent.click(screen.getByRole("button", { name: "Save" }));

    expect(actions.onRevise).toHaveBeenCalledWith({ outcome: "connected" });
  });

  it("lets an edit clear the words while an outcome stays, and clears the outcome only for words", async () => {
    const actions = renderCard({ ...noAnswer, body: "Rang twice." });

    await userEvent.click(screen.getByRole("button", { name: "Edit" }));
    const editor = await screen.findByRole("textbox", { name: "Edit note" });
    await act(async () => {
      editorOf(editor).commands.setContent("");
    });
    await userEvent.click(screen.getByRole("radio", { name: "No answer" }));
    expect(screen.getByRole("button", { name: "Save" })).toBeDisabled();
    await userEvent.click(screen.getByRole("radio", { name: "Left voicemail" }));
    await userEvent.click(screen.getByRole("button", { name: "Save" }));

    expect(actions.onRevise).toHaveBeenCalledWith({ body: "", outcome: "voicemail" });
  });

  it("offers no outcome to a company's call note", async () => {
    renderCard({ ...noAnswer, body: "Spoke to the switchboard.", outcome: null }, false);

    await userEvent.click(screen.getByRole("button", { name: "Edit" }));

    expect(screen.queryByRole("radiogroup", { name: "How did the call go?" })).not.toBeInTheDocument();
  });
});

describe("a note proving a consent answer", () => {
  const LOCK = "Proof of consent, kept while the answer stands";
  const proof: PersonNote = {
    ...noAnswer,
    id: "n2",
    kind: "general",
    body: "Agreed to be considered for every role.",
    outcome: null,
    editable: false,
    lockedAsConsentProof: true,
    consentProof: "all_roles",
  };

  it("draws a lock in place of Edit and Delete, and can still be pinned", async () => {
    const actions = renderCard(proof, false);

    expect(screen.getByRole("img", { name: LOCK })).toHaveAttribute("title", LOCK);
    expect(screen.getByText("Consent · all roles")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Edit" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Delete" })).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Pin" }));
    expect(actions.onPin).toHaveBeenCalled();
  });

  it("carries its tag whatever kind it was logged as, a call on a timeline included", () => {
    render(
      <ul>
        <NoteCard
          note={{ ...proof, kind: "call" }}
          lead={{ mark: null, heading: "Call with Fatima" }}
          actions={{ onPin: vi.fn(), onRevise: vi.fn(), onRemove: vi.fn(), busy: false }}
        />
      </ul>,
    );

    expect(screen.getByText("Call with Fatima")).toBeInTheDocument();
    expect(screen.getByText("Consent · all roles")).toBeInTheDocument();
    expect(screen.getByRole("img", { name: LOCK })).toBeInTheDocument();
  });

  it("says why when the note became proof after it was read and the delete is refused, and reads the notes again", async () => {
    const stale: PersonNote = { ...proof, editable: true, lockedAsConsentProof: false, consentProof: null };
    const remove = vi.fn().mockRejectedValue(
      new ApiRequestError({ code: "CONSENT_PROOF_LOCKED", detail: "server", status: 409, correlationId: "ref-1" }),
    );
    const refresh = vi.fn();
    function StaleCard() {
      const actions = useNoteCardActions(stale, { pin: vi.fn(), revise: vi.fn(), remove, restore: vi.fn() }, refresh);
      return (
        <ul>
          <NoteCard note={stale} actions={actions} />
        </ul>
      );
    }
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { mutations: { retry: false } } })}>
        <ToastProvider>
          <StaleCard />
        </ToastProvider>
      </QueryClientProvider>,
    );

    await userEvent.click(screen.getByRole("button", { name: "Delete" }));
    await userEvent.click(await screen.findByRole("button", { name: "Delete note" }));

    expect(
      await screen.findByText(
        "This note proves a consent answer, so it stays as written. Record a new answer to correct it.",
      ),
    ).toBeInTheDocument();
    expect(refresh).toHaveBeenCalled();
  });
});
