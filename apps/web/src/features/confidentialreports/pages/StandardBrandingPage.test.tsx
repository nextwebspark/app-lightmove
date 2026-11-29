import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { saveBlob } from "../../../lib/saveBlob";
import { aUser, aWorkspace } from "../../../test/fixtures/user";
import type { User } from "../../auth/api/types";
import * as reportSettingsApi from "../api/reportSettingsApi";
import type { ReportSettings } from "../api/types";
import * as reportTemplatesApi from "../api/reportTemplatesApi";
import { StandardBrandingPage } from "./StandardBrandingPage";

vi.mock("../api/reportSettingsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/reportSettingsApi")>()),
  getReportSettings: vi.fn(),
  putReportSettings: vi.fn(),
  uploadPrintLogo: vi.fn(),
  removePrintLogo: vi.fn(),
  getPrintLogo: vi.fn(),
  downloadPreview: vi.fn(),
  downloadStandardStartingPoint: vi.fn(),
}));
vi.mock("../api/reportTemplatesApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/reportTemplatesApi")>()),
  listReportTemplates: vi.fn(),
}));
vi.mock("../../../lib/saveBlob", () => ({ saveBlob: vi.fn() }));

const currentUser: User = aUser({
  fullName: "Yara Haddad",
  title: "Head of Executive Search",
  workspace: aWorkspace({ name: "Northwind Partners" }),
});
vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: currentUser }),
}));

const DEFAULTS: ReportSettings = {
  accentColour: "#1F2A37",
  defaultAccentColour: "#1F2A37",
  showCreditLine: true,
  printLogo: null,
  workspaceLogo: false,
  pdfPreview: true,
  defaultAttachments: ["cv"],
  updatedAt: null,
};

function renderPage() {
  return render(
    <MemoryRouter>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <StandardBrandingPage />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

describe("StandardBrandingPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(reportSettingsApi.getReportSettings).mockResolvedValue(DEFAULTS);
    vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([]);
    vi.mocked(reportSettingsApi.getPrintLogo).mockResolvedValue(new Blob(["png"], { type: "image/png" }));
    URL.createObjectURL = vi.fn(() => "blob:logo");
    URL.revokeObjectURL = vi.fn();
  });

  it("with no logo anywhere, says the firm's name stands in, and the preview draws it", async () => {
    renderPage();

    expect(await screen.findByText("No logo")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Upload print logo" })).toBeInTheDocument();
    expect(screen.getAllByText("Northwind Partners").length).toBeGreaterThan(0);
    expect(screen.getByText("Prepared with Uncava")).toBeInTheDocument();
  });

  it("saves a picked swatch and the credit line switched off", async () => {
    vi.mocked(reportSettingsApi.putReportSettings).mockResolvedValue({
      ...DEFAULTS,
      accentColour: "#0F5C63",
      showCreditLine: false,
      updatedAt: "2026-10-04T09:00:00Z",
    });
    renderPage();

    const save = await screen.findByRole("button", { name: "Save branding" });
    expect(save).toBeDisabled();
    await userEvent.click(screen.getByRole("radio", { name: "Teal" }));
    await userEvent.click(
      screen.getByRole("switch", {
        name: "Show Prepared with Uncava on the last page",
      }),
    );
    expect(screen.queryByText("Prepared with Uncava")).not.toBeInTheDocument();
    await userEvent.click(save);

    await waitFor(() =>
      expect(reportSettingsApi.putReportSettings).toHaveBeenCalledWith({
        accentColour: "#0F5C63",
        showCreditLine: false,
        defaultAttachments: ["cv"],
      }),
    );
    expect(await screen.findByText("Branding saved")).toBeInTheDocument();
  });

  it("ticks the documents every new report attaches, never another report", async () => {
    vi.mocked(reportSettingsApi.putReportSettings).mockResolvedValue({
      ...DEFAULTS,
      defaultAttachments: ["reference"],
      updatedAt: "2026-10-04T09:00:00Z",
    });
    renderPage();

    const attach = await screen.findByRole("region", { name: "Attach by default" });
    expect(within(attach).getByRole("checkbox", { name: "CV" })).toHaveAttribute("aria-checked", "true");
    expect(within(attach).queryByRole("checkbox", { name: "Confidential report" })).not.toBeInTheDocument();
    await userEvent.click(within(attach).getByRole("checkbox", { name: "CV" }));
    await userEvent.click(within(attach).getByRole("checkbox", { name: "Reference" }));
    await userEvent.click(screen.getByRole("button", { name: "Save branding" }));

    await waitFor(() =>
      expect(reportSettingsApi.putReportSettings).toHaveBeenCalledWith({
        accentColour: "#1F2A37",
        showCreditLine: true,
        defaultAttachments: ["reference"],
      }),
    );
  });

  it("refuses a colour that is not six hex digits, and warns of one too light to print", async () => {
    renderPage();

    const hex = await screen.findByRole("textbox", {
      name: "Accent colour, as hex",
    });
    await userEvent.clear(hex);
    await userEvent.type(hex, "teal");
    expect(screen.getByText("Enter a colour as six hex digits, like #0F5C63.")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Save branding" })).toBeDisabled();

    await userEvent.click(screen.getByRole("radio", { name: "Gold" }));
    expect(
      screen.getByText(/against white\. Headings and rating bars this light are hard to read in print/),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Save branding" })).toBeEnabled();
  });

  it("uploads a print logo at once, and warns when it is too narrow to print sharp", async () => {
    vi.mocked(reportSettingsApi.uploadPrintLogo).mockResolvedValue({
      ...DEFAULTS,
      printLogo: {
        fileName: "logo.png",
        contentType: "image/png",
        widthPx: 420,
        heightPx: 140,
        belowPrintWidth: true,
      },
      updatedAt: "2026-10-04T09:00:00Z",
    });
    renderPage();

    const file = new File(["png"], "logo.png", { type: "image/png" });
    await userEvent.upload(await screen.findByLabelText("Print logo file"), file);

    expect(reportSettingsApi.uploadPrintLogo).toHaveBeenCalledWith(file);
    expect(await screen.findByText("logo.png")).toBeInTheDocument();
    expect(
      screen.getByText("This logo is 420 px wide and may print blurred. Upload one at least 600 px wide."),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Use the workspace logo" })).toBeInTheDocument();
  });

  it("keeps the unsaved accent and credit line across a logo upload", async () => {
    vi.mocked(reportSettingsApi.uploadPrintLogo).mockResolvedValue({
      ...DEFAULTS,
      printLogo: {
        fileName: "logo.png",
        contentType: "image/png",
        widthPx: 800,
        heightPx: 200,
        belowPrintWidth: false,
      },
      updatedAt: "2026-10-04T09:00:00Z",
    });
    renderPage();

    await userEvent.click(await screen.findByRole("radio", { name: "Teal" }));
    const creditLine = screen.getByRole("switch", { name: "Show Prepared with Uncava on the last page" });
    await userEvent.click(creditLine);
    await userEvent.upload(screen.getByLabelText("Print logo file"), new File(["png"], "logo.png", { type: "image/png" }));

    expect(await screen.findByText("logo.png")).toBeInTheDocument();
    expect(screen.getByRole("radio", { name: "Teal" })).toHaveAttribute("aria-checked", "true");
    expect(screen.getByRole("switch", { name: "Show Prepared with Uncava on the last page" })).not.toBeChecked();
    expect(screen.getByRole("button", { name: "Save branding" })).toBeEnabled();
  });

  it("refuses a logo over 2 MB before sending it", async () => {
    renderPage();

    const large = new File([new Uint8Array(2 * 1024 * 1024 + 1)], "logo.png", {
      type: "image/png",
    });
    await userEvent.upload(await screen.findByLabelText("Print logo file"), large);

    expect(
      await screen.findByText("That logo is over 2 MB. Save a smaller copy and upload it again."),
    ).toBeInTheDocument();
    expect(reportSettingsApi.uploadPrintLogo).not.toHaveBeenCalled();
  });

  it("downloads the full preview in the colours on screen, as Word where no PDF can be made", async () => {
    vi.mocked(reportSettingsApi.getReportSettings).mockResolvedValue({
      ...DEFAULTS,
      pdfPreview: false,
    });
    const document = new Blob(["docx"]);
    vi.mocked(reportSettingsApi.downloadPreview).mockResolvedValue(document);
    renderPage();

    await userEvent.click(await screen.findByRole("radio", { name: "Burgundy" }));
    await userEvent.click(screen.getByRole("button", { name: "Download full preview" }));

    await waitFor(() =>
      expect(reportSettingsApi.downloadPreview).toHaveBeenCalledWith(
        { accentColour: "#7A1F2B", showCreditLine: true },
        "docx",
      ),
    );
    expect(saveBlob).toHaveBeenCalledWith(document, "Confidential report preview.docx");
  });

  it("says why a preview could not be made", async () => {
    vi.mocked(reportSettingsApi.downloadPreview).mockRejectedValue(
      new ApiRequestError({
        code: "DOCUMENT_PDF_UNAVAILABLE",
        detail: "x",
        status: 503,
        correlationId: "c1",
      }),
    );
    renderPage();

    await userEvent.click(await screen.findByRole("button", { name: "Download full preview" }));

    expect(
      await screen.findByText("The PDF couldn't be made just now. Try again in a moment, or download the original."),
    ).toBeInTheDocument();
  });
});
