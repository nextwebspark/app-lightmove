import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { listPool } from "../../candidates/api/poolApi";
import type { PoolPage } from "../../candidates/api/types";
import * as privacyRequestsApi from "../api/privacyRequestsApi";
import { LogPrivacyRequestModal } from "./LogPrivacyRequestModal";

vi.mock("../../candidates/api/poolApi", () => ({ listPool: vi.fn() }));
vi.mock("../api/privacyRequestsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/privacyRequestsApi")>()),
  logPrivacyRequest: vi.fn(),
}));

const POOL = {
  people: [{ personId: "p1", fullName: "Huda Al-Sayed", title: "CFO", companyName: "Gulf Bank" }],
  totalCount: 1,
} as unknown as PoolPage;

function renderModal(onClose = vi.fn()) {
  render(
    <MemoryRouter>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <LogPrivacyRequestModal today="2026-12-10" onClose={onClose} />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
  return onClose;
}

async function fillIn() {
  await userEvent.type(screen.getByPlaceholderText("Search candidates"), "Huda");
  await userEvent.click(await screen.findByRole("button", { name: /Huda Al-Sayed/ }));
  await userEvent.click(screen.getByRole("radio", { name: "Correct their details" }));
  await userEvent.type(screen.getByPlaceholderText("Optional, e.g. DSR-15"), "DSR-14");
}

describe("LogPrivacyRequestModal", () => {
  beforeEach(() => {
    vi.mocked(listPool).mockResolvedValue(POOL);
    vi.mocked(privacyRequestsApi.logPrivacyRequest).mockReset();
  });

  it("logs the person, what they asked for, the day it arrived and the firm's reference", async () => {
    vi.mocked(privacyRequestsApi.logPrivacyRequest).mockResolvedValue({} as never);
    const onClose = renderModal();
    expect(screen.getByRole("button", { name: "Log request" })).toBeDisabled();

    await fillIn();
    await userEvent.click(screen.getByRole("button", { name: "Log request" }));

    expect(privacyRequestsApi.logPrivacyRequest).toHaveBeenCalledWith({
      personId: "p1",
      right: "correction",
      receivedOn: "2026-12-10",
      reference: "DSR-14",
    });
    expect(onClose).toHaveBeenCalled();
  });

  it("puts the server's refusal of the reference under the reference", async () => {
    vi.mocked(privacyRequestsApi.logPrivacyRequest).mockRejectedValue(
      new ApiRequestError({
        code: "VALIDATION_FAILED",
        detail: "Validation failed",
        status: 400,
        correlationId: "c1",
        fieldErrors: { requestReference: "Use your own reference, never their name" },
      }),
    );
    const onClose = renderModal();

    await fillIn();
    await userEvent.click(screen.getByRole("button", { name: "Log request" }));

    expect(await screen.findByText("Use your own reference, never their name")).toBeInTheDocument();
    expect(onClose).not.toHaveBeenCalled();
  });
});
