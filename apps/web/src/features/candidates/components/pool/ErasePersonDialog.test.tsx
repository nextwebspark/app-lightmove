import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../../components/ui/Toast";
import { ApiRequestError } from "../../../../lib/apiClient";
import { saveBlob } from "../../../../lib/saveBlob";
import { useEscapeKey } from "../../../../lib/useEscapeKey";
import * as poolApi from "../../api/poolApi";
import type { PersonErasureConfirmation, PersonErasurePreview } from "../../api/types";
import { ErasePersonDialog } from "./ErasePersonDialog";

vi.mock("../../api/poolApi", async (importOriginal) => ({
  ...(await importOriginal<typeof poolApi>()),
  getErasePreview: vi.fn(),
  erasePerson: vi.fn(),
}));
vi.mock("../../../../lib/saveBlob", () => ({ saveBlob: vi.fn() }));

const NO_REQUEST = { requestReference: null, requestReceivedOn: null };

const LETTER: PersonErasureConfirmation = {
  fileName: "deletion-confirmation-noor-haddad-2026-12-07.html",
  html: "<!doctype html><p>Your personal data has been deleted</p>",
  text: "Your personal data has been deleted",
};

const PREVIEW: PersonErasurePreview = {
  personId: "person-1",
  fullName: "Noor Haddad",
  positions: 2,
  notes: 1,
  documents: 1,
  files: 3,
  emails: 6,
  outreachRuns: 2,
  meetings: 1,
  recordings: 1,
  tasks: 0,
  blockedBy: null,
  requestedOn: null,
};

function renderDialog(onErased = vi.fn()) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <ErasePersonDialog personId="person-1" fullName="Noor Haddad" onClose={vi.fn()} onErased={onErased} />
      </ToastProvider>
    </QueryClientProvider>,
  );
  return onErased;
}

describe("ErasePersonDialog", () => {
  beforeEach(() => {
    vi.mocked(poolApi.getErasePreview).mockResolvedValue(PREVIEW);
    vi.mocked(poolApi.erasePerson).mockResolvedValue(LETTER);
  });
  afterEach(() => vi.restoreAllMocks());

  it("counts what goes, deletes once the name is typed back, then offers the letter until Done", async () => {
    const onErased = renderDialog();

    expect(await screen.findByText(/documents? \(3 files\)/)).toBeInTheDocument();
    expect(screen.getByText(/emails and 2 outreach runs/)).toBeInTheDocument();
    const confirm = screen.getByRole("button", { name: "Delete permanently" });
    expect(confirm).toBeDisabled();
    expect(screen.getByRole("checkbox", { name: /suppression list/ })).toBeChecked();

    await userEvent.type(screen.getByLabelText("Full name"), "  noor   haddad ");
    expect(confirm).toBeEnabled();
    await userEvent.click(confirm);

    await waitFor(() =>
      expect(poolApi.erasePerson).toHaveBeenCalledWith("person-1", "  noor   haddad ", true, NO_REQUEST),
    );
    expect(await screen.findByRole("dialog", { name: "Noor Haddad was deleted permanently" })).toBeInTheDocument();
    expect(onErased).not.toHaveBeenCalled();

    await userEvent.click(screen.getByRole("button", { name: "Download letter" }));
    expect(saveBlob).toHaveBeenCalledWith(expect.any(Blob), LETTER.fileName);

    await userEvent.click(screen.getByRole("button", { name: "Done" }));
    expect(onErased).toHaveBeenCalled();
  });

  it("keeps the letter through Escape, so the drawer beneath can't take it away", async () => {
    const closeDrawer = vi.fn();
    function DrawerBeneath() {
      useEscapeKey(true, closeDrawer);
      return null;
    }
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const onErased = vi.fn();
    render(
      <QueryClientProvider client={queryClient}>
        <ToastProvider>
          <DrawerBeneath />
          <ErasePersonDialog personId="person-1" fullName="Noor Haddad" onClose={vi.fn()} onErased={onErased} />
        </ToastProvider>
      </QueryClientProvider>,
    );
    await screen.findByText(/call recording/);
    await userEvent.type(screen.getByLabelText("Full name"), "Noor Haddad");
    await userEvent.click(screen.getByRole("button", { name: "Delete permanently" }));
    await screen.findByRole("dialog", { name: "Noor Haddad was deleted permanently" });

    await userEvent.keyboard("{Escape}");

    expect(screen.getByRole("dialog", { name: "Noor Haddad was deleted permanently" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Done" })).toBeInTheDocument();
    expect(closeDrawer).not.toHaveBeenCalled();
    expect(onErased).not.toHaveBeenCalled();
  });

  it("logs the request it answers, its day prefilled from their privacy page, and refuses a reference naming them", async () => {
    vi.mocked(poolApi.getErasePreview).mockResolvedValue({ ...PREVIEW, requestedOn: "2026-12-02" });
    renderDialog();
    await screen.findByText(/call recording/);

    expect(screen.getByLabelText(/^Received on/)).toHaveValue("2026-12-02");
    expect(screen.getByText("When they asked on their privacy page")).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText("Full name"), "Noor Haddad");
    const confirm = screen.getByRole("button", { name: "Delete permanently" });

    await userEvent.type(screen.getByLabelText(/^Your reference/), "Noor Haddad");
    expect(screen.getByText("Letters, numbers and . _ / # - only")).toBeInTheDocument();
    expect(confirm).toBeDisabled();

    await userEvent.clear(screen.getByLabelText(/^Your reference/));
    await userEvent.type(screen.getByLabelText(/^Your reference/), "DSR_haddad_14");
    expect(screen.getByText("Use your own reference, never their name")).toBeInTheDocument();
    expect(confirm).toBeDisabled();

    await userEvent.clear(screen.getByLabelText(/^Your reference/));
    await userEvent.type(screen.getByLabelText(/^Your reference/), " DSR-14 ");
    await userEvent.click(confirm);

    await waitFor(() =>
      expect(poolApi.erasePerson).toHaveBeenCalledWith("person-1", "Noor Haddad", true, {
        requestReference: "DSR-14",
        requestReceivedOn: "2026-12-02",
      }),
    );
  });

  it("can leave them off the suppression list", async () => {
    renderDialog();
    await screen.findByText(/call recording/);

    await userEvent.click(screen.getByRole("checkbox", { name: /suppression list/ }));
    await userEvent.type(screen.getByLabelText("Full name"), "Noor Haddad");
    await userEvent.click(screen.getByRole("button", { name: "Delete permanently" }));

    await waitFor(() =>
      expect(poolApi.erasePerson).toHaveBeenCalledWith("person-1", "Noor Haddad", false, NO_REQUEST),
    );
  });

  it("says an email is sending, and deletes nothing, when the server refuses for that", async () => {
    vi.mocked(poolApi.erasePerson).mockRejectedValue(
      new ApiRequestError({ code: "PERSON_ERASE_SEND_IN_FLIGHT", detail: "sending", status: 409, correlationId: "none" }),
    );
    const onErased = renderDialog();
    await screen.findByText(/call recording/);

    await userEvent.type(screen.getByLabelText("Full name"), "Noor Haddad");
    await userEvent.click(screen.getByRole("button", { name: "Delete permanently" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("An email to this person is sending right now");
    expect(onErased).not.toHaveBeenCalled();
  });
});
