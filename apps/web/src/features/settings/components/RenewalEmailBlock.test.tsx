import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import * as templateApi from "../api/privacyEmailTemplateApi";
import type { PrivacyEmailTemplate } from "../api/privacyEmailTemplateApi";
import { RenewalEmailBlock } from "./RenewalEmailBlock";

vi.mock("../api/privacyEmailTemplateApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/privacyEmailTemplateApi")>()),
  getRenewalTemplate: vi.fn(),
  putRenewalTemplate: vi.fn(),
  resetRenewalTemplate: vi.fn(),
}));

const DEFAULT: PrivacyEmailTemplate = {
  kind: "consent_renewal",
  subject: "Your consent to keep your details ends on {{endsOn}}",
  body: "Dear {{firstName}},\n\nThat consent ends on {{endsOn}}.",
  custom: false,
  defaultSubject: "Your consent to keep your details ends on {{endsOn}}",
  defaultBody: "Dear {{firstName}},\n\nThat consent ends on {{endsOn}}.",
  variables: ["firstName", "firmName", "agreedOn", "endsOn", "months"],
  updatedByName: null,
  updatedAt: null,
};

function renderBlock() {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>
        <RenewalEmailBlock firmName="Meridian Search Partners" keepOnFileMonths={24} />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

describe("RenewalEmailBlock", () => {
  beforeEach(() => {
    vi.mocked(templateApi.getRenewalTemplate).mockResolvedValue(DEFAULT);
    vi.mocked(templateApi.putRenewalTemplate).mockReset();
  });

  it("previews the firm's words filled in a dialog, refuses a variable it cannot fill, and saves (#1477)", async () => {
    vi.mocked(templateApi.putRenewalTemplate).mockResolvedValue({ ...DEFAULT, custom: true });
    const user = userEvent.setup();
    renderBlock();

    expect(
      await screen.findByText("Sent once, 30 days before all-roles consent ends · Uncava's default wording"),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Edit reminder email" }));
    const dialog = screen.getByRole("dialog", { name: "Reminder email" });
    const preview = within(dialog).getByRole("region", { name: "Renewal preview" });
    expect(within(preview).getByText("Your consent to keep your details ends on 14 Oct 2026")).toBeInTheDocument();
    expect(within(preview).getByText(/Always added: the Choose your answer button, how we use AI/)).toBeInTheDocument();

    const message = screen.getByLabelText(/^Message/);
    await user.type(message, " Ask {{{{consultant}}");
    expect(screen.getByRole("alert")).toHaveTextContent("Not a variable: {{consultant}}");
    expect(screen.getByRole("button", { name: "Save wording" })).toBeDisabled();

    await user.clear(message);
    await user.type(message, "Dear {{{{firstName}}, shall we keep your details?");
    await user.click(screen.getByRole("button", { name: "Save wording" }));
    await waitFor(() =>
      expect(templateApi.putRenewalTemplate).toHaveBeenCalledWith(
        "Your consent to keep your details ends on {{endsOn}}",
        "Dear {{firstName}}, shall we keep your details?",
      ),
    );
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
  });

  it("drops the draft on Cancel without saving", async () => {
    const user = userEvent.setup();
    renderBlock();

    await user.click(await screen.findByRole("button", { name: "Edit reminder email" }));
    await user.type(screen.getByLabelText(/^Message/), " Thank you.");
    await user.click(screen.getByRole("button", { name: "Cancel" }));

    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(templateApi.putRenewalTemplate).not.toHaveBeenCalled();
    await user.click(screen.getByRole("button", { name: "Edit reminder email" }));
    expect(screen.getByLabelText(/^Message/)).toHaveValue(DEFAULT.body);
  });

  it("refuses any braced name it cannot fill and inserts a variable where the cursor is", async () => {
    const user = userEvent.setup();
    renderBlock();

    await user.click(await screen.findByRole("button", { name: "Edit reminder email" }));
    const subject = screen.getByLabelText(/^Subject/);
    await user.clear(subject);
    await user.type(subject, "Hi {{{{first_name}}");
    expect(screen.getByRole("alert")).toHaveTextContent("Not a variable: {{first_name}}");

    await user.clear(subject);
    await user.type(subject, "Hi , ends soon");
    await user.keyboard("{ArrowLeft>11/}");
    await user.click(screen.getByRole("button", { name: "{{firstName}}" }));
    expect(subject).toHaveValue("Hi {{firstName}}, ends soon");
  });

  it("says why the editor is missing when the template cannot be read", async () => {
    vi.mocked(templateApi.getRenewalTemplate).mockRejectedValue(new Error("offline"));
    renderBlock();

    expect(await screen.findByRole("alert")).toHaveTextContent(/^Reminder email:/);
  });
});
