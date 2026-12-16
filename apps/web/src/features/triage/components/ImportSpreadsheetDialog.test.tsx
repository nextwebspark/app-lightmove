import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui/Toast";
import { ApiRequestError } from "../../../lib/apiClient";
import type { CustomColumn } from "../../customcolumns/api/types";
import * as importApi from "../api/importApi";
import type { ImportPreview, ImportSummary } from "../api/importTypes";
import { ImportSpreadsheetDialog } from "./ImportSpreadsheetDialog";

vi.mock("../api/importApi", async (importOriginal) => ({
  ...(await importOriginal<typeof importApi>()),
  previewImport: vi.fn(),
  commitImport: vi.fn(),
  saveTemplate: vi.fn(),
}));

const ethnicity: CustomColumn = {
  id: "cc1",
  target: "candidate",
  fieldKey: "ethnicity",
  label: "Ethnicity",
  dataType: "text",
  displayOrder: 0,
  hidden: false,
};

/** Company mapped to a field, an unknown header proposed as a new column. The ordinary case. */
const preview: ImportPreview = {
  fileName: "longlist.csv",
  rowCount: 2,
  mappingSource: "model",
  availableFields: [
    { value: "companyName", label: "Company", target: "company" },
    { value: "candidateName", label: "Name", target: "candidate" },
    { value: "candidateEmail", label: "Email", target: "candidate" },
  ],
  columns: [
    {
      index: 0,
      header: "Organisation",
      valueShape: "short_text",
      sampleValues: ["ACWA Power"],
      linkedinProfileCount: 0,
      linkedinCompanyCount: 0,
      mapping: {
        index: 0,
        header: "Organisation",
        targetField: "companyName",
        customFieldKey: null,
        customLabel: null,
        customTarget: null,
        customType: null,
      },
    },
    {
      index: 1,
      header: "Ethnicity",
      valueShape: "short_text",
      sampleValues: ["Lebanese"],
      linkedinProfileCount: 0,
      linkedinCompanyCount: 0,
      mapping: {
        index: 1,
        header: "Ethnicity",
        targetField: null,
        customFieldKey: null,
        customLabel: "Ethnicity",
        customTarget: "candidate",
        customType: "text",
      },
    },
  ],
  enrichment: { profilesOffered: true, companiesOffered: true, autoEnrichLimit: 250, allowanceLeft: null },
};

/** The same file with a LinkedIn column: two distinct profiles, so enrichment can be offered. */
const withLinkedIn = (profiles: number, offer: Partial<ImportPreview["enrichment"]> = {}): ImportPreview => ({
  ...preview,
  availableFields: [...preview.availableFields, { value: "candidateLinkedin", label: "LinkedIn", target: "candidate" }],
  columns: [
    ...preview.columns,
    {
      index: 2,
      header: "LinkedIn",
      valueShape: "url",
      sampleValues: ["https://www.linkedin.com/in/layla-haddad/"],
      linkedinProfileCount: profiles,
      linkedinCompanyCount: 0,
      mapping: {
        index: 2,
        header: "LinkedIn",
        targetField: "candidateLinkedin",
        customFieldKey: null,
        customLabel: null,
        customTarget: null,
        customType: null,
      },
    },
  ],
  enrichment: { ...preview.enrichment, ...offer },
});

const summary: ImportSummary = {
  rowsRead: 2,
  companiesCreated: 2,
  companiesUpdated: 0,
  companiesSkipped: 0,
  candidatesCreated: 2,
  candidatesUpdated: 0,
  customColumnsCreated: ["Ethnicity"],
  rowErrors: [],
      rowWarnings: [],
  enrichment: null,
};

const onImported = vi.fn();

function renderDialog(customColumns: CustomColumn[] = []) {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>
        <ImportSpreadsheetDialog
          open
          projectId="p1"
          customColumns={customColumns}
          onClose={vi.fn()}
          onImported={onImported}
        />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

/** Uploading through the hidden input the dropzone drives — the same path a click-and-pick takes. */
async function choose(name = "longlist.csv") {
  const file = new File(["Organisation,Ethnicity\nACWA Power,Lebanese\n"], name, { type: "text/csv" });
  await userEvent.upload(screen.getByLabelText(/Spreadsheet to import/i), file);
  return file;
}

/** A server refusal, as `apiClient` throws it. */
function problem(code: string, fieldErrors?: Record<string, string>) {
  return new ApiRequestError({ code, detail: "refused", status: 400, correlationId: "c1", fieldErrors });
}

/**
 * The mapping step is the reason this dialog has three steps rather than one. A file's headers will
 * not match ours, and a mapping applied without being shown writes a consultant's data into the
 * wrong fields silently — so what it shows, and what a correction actually sends, is what these test.
 */
describe("ImportSpreadsheetDialog", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(importApi.previewImport).mockResolvedValue(preview);
    vi.mocked(importApi.commitImport).mockResolvedValue(summary);
  });

  it("shows every column of the file with what it will import as", async () => {
    renderDialog();
    await choose();

    expect(await screen.findByText("Organisation")).toBeInTheDocument();
    expect(screen.getByText("Ethnicity")).toBeInTheDocument();
    // The sample value comes from the browser's own file and never went to the model.
    expect(screen.getByText("ACWA Power")).toBeInTheDocument();
    expect(screen.getByLabelText(/What "Organisation" imports as/i)).toHaveValue("field:companyName");
  });

  it("commits the mapping the user did not touch", async () => {
    renderDialog();
    const file = await choose();

    await userEvent.click(await screen.findByRole("button", { name: /Import 2 rows/i }));

    await waitFor(() => expect(importApi.commitImport).toHaveBeenCalled());
    const [projectId, sent, columns] = vi.mocked(importApi.commitImport).mock.calls[0];
    expect(projectId).toBe("p1");
    // The same File object both calls carry — there is no import held open between the two.
    expect(sent).toBe(file);
    expect(columns[0].targetField).toBe("companyName");
    expect(columns[1].customLabel).toBe("Ethnicity");
  });

  it("sends a correction rather than the proposal", async () => {
    renderDialog();
    await choose();

    await userEvent.selectOptions(
      await screen.findByLabelText(/What "Ethnicity" imports as/i),
      "field:candidateName",
    );
    await userEvent.click(screen.getByRole("button", { name: /Import 2 rows/i }));

    await waitFor(() => expect(importApi.commitImport).toHaveBeenCalled());
    const columns = vi.mocked(importApi.commitImport).mock.calls[0][2];
    expect(columns[1].targetField).toBe("candidateName");
    // Cleared, not merely overridden: a stale label would have the server define a column nobody asked for.
    expect(columns[1].customLabel).toBeNull();
  });

  it("drops a column the user chose not to import", async () => {
    renderDialog();
    await choose();

    await userEvent.selectOptions(await screen.findByLabelText(/What "Ethnicity" imports as/i), "ignore");
    await userEvent.click(screen.getByRole("button", { name: /Import 2 rows/i }));

    await waitFor(() => expect(importApi.commitImport).toHaveBeenCalled());
    const columns = vi.mocked(importApi.commitImport).mock.calls[0][2];
    expect(columns[1].targetField).toBeNull();
    expect(columns[1].customLabel).toBeNull();
    expect(columns[1].customFieldKey).toBeNull();
  });

  it("offers a column the mandate already has, so a second import fills it", async () => {
    renderDialog([ethnicity]);
    await choose();

    const select = await screen.findByLabelText(/What "Ethnicity" imports as/i);
    await userEvent.selectOptions(select, "custom:candidate:ethnicity");
    await userEvent.click(screen.getByRole("button", { name: /Import 2 rows/i }));

    await waitFor(() => expect(importApi.commitImport).toHaveBeenCalled());
    const columns = vi.mocked(importApi.commitImport).mock.calls[0][2];
    expect(columns[1].customFieldKey).toBe("ethnicity");
    expect(columns[1].customLabel).toBeNull();
    expect(columns[1].customTarget).toBe("candidate");
  });

  it("carries the target when the column already there is about the company", async () => {
    // The server looks an existing column up by `target:fieldKey`. Sent without the target it read
    // `candidate:sector`, matched nothing, defined nothing, and dropped the column's values for
    // every row — under a summary that said the import succeeded.
    renderDialog([{ ...ethnicity, id: "cc2", target: "company", fieldKey: "sector", label: "Sector" }]);
    await choose();

    const select = await screen.findByLabelText(/What "Ethnicity" imports as/i);
    await userEvent.selectOptions(select, "custom:company:sector");
    await userEvent.click(screen.getByRole("button", { name: /Import 2 rows/i }));

    await waitFor(() => expect(importApi.commitImport).toHaveBeenCalled());
    const columns = vi.mocked(importApi.commitImport).mock.calls[0][2];
    expect(columns[1].customFieldKey).toBe("sector");
    expect(columns[1].customTarget).toBe("company");
  });

  it("stops a second column claiming a built-in field the first one has", async () => {
    renderDialog();
    await choose();

    await screen.findByLabelText(/What "Organisation" imports as/i);
    const option = screen
      .getByLabelText(/What "Ethnicity" imports as/i)
      .querySelector<HTMLOptionElement>('option[value="field:companyName"]');
    expect(option).toBeDisabled();
  });

  it("lets a new column be renamed and retyped before it is created", async () => {
    renderDialog();
    await choose();

    const name = await screen.findByLabelText(/Name of the new column for "Ethnicity"/i);
    await userEvent.clear(name);
    await userEvent.type(name, "Heritage");
    await userEvent.selectOptions(
      screen.getByLabelText(/What the new column for "Ethnicity" describes/i),
      "company",
    );
    await userEvent.click(screen.getByRole("button", { name: /Import 2 rows/i }));

    await waitFor(() => expect(importApi.commitImport).toHaveBeenCalled());
    const columns = vi.mocked(importApi.commitImport).mock.calls[0][2];
    expect(columns[1].customLabel).toBe("Heritage");
    expect(columns[1].customTarget).toBe("company");
  });

  it("says when the header matcher answered rather than the assistant", async () => {
    // Worth saying plainly: the fallback is confident about far less, and on a machine with no
    // Application Default Credentials it is what every user gets.
    vi.mocked(importApi.previewImport).mockResolvedValue({
      ...preview,
      mappingSource: "headerMatcher",
    });
    renderDialog();
    await choose();

    expect(await screen.findByText(/matched by header name/i)).toBeInTheDocument();
  });

  it("reports what the import did, and what it skipped", async () => {
    vi.mocked(importApi.commitImport).mockResolvedValue({
      ...summary,
      companiesCreated: 1,
      candidatesCreated: 1,
      rowErrors: [{ rowNumber: 2, message: "row carries neither a company name nor a person's name" }],
    });
    renderDialog();
    await choose();
    await userEvent.click(await screen.findByRole("button", { name: /Import 2 rows/i }));

    expect(await screen.findByText(/1 row skipped/i)).toBeInTheDocument();
    expect(screen.getByText("Row 2")).toBeInTheDocument();
    expect(screen.getByText(/New column on this mandate: Ethnicity/i)).toBeInTheDocument();
    expect(onImported).toHaveBeenCalled();
  });

  it("keeps the user on the file step when the file cannot be read", async () => {
    vi.mocked(importApi.previewImport).mockRejectedValue(new Error("nope"));
    renderDialog();
    await choose("broken.csv");

    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(screen.getByLabelText(/Spreadsheet to import/i)).toBeInTheDocument();
    expect(importApi.commitImport).not.toHaveBeenCalled();
  });

  it("retries the same file rather than making the user find it again", async () => {
    // The file used to be discarded on failure, which turned a transient error into a trip back to
    // the file picker to ask exactly the same question.
    vi.mocked(importApi.previewImport).mockRejectedValueOnce(problem("IMPORT_FILE_UNREADABLE"));
    renderDialog();
    const file = await choose();
    await screen.findByRole("alert");

    vi.mocked(importApi.previewImport).mockResolvedValue(preview);
    await userEvent.click(screen.getByRole("button", { name: /Try again/i }));

    expect(await screen.findByText(/Organisation/)).toBeInTheDocument();
    expect(importApi.previewImport).toHaveBeenLastCalledWith("p1", file);
  });

  it("offers the sample file for a failure the sample file would fix", async () => {
    vi.mocked(importApi.previewImport).mockRejectedValue(problem("IMPORT_FILE_UNREADABLE"));
    renderDialog();
    await choose("broken.csv");

    await screen.findByRole("alert");
    expect(screen.getAllByRole("button", { name: /Download a sample file/i })).toHaveLength(2);
  });

  it("offers neither retry nor the sample file for a refusal that will not change", async () => {
    vi.mocked(importApi.previewImport).mockRejectedValue(problem("FORBIDDEN"));
    renderDialog();
    await choose();

    await screen.findByRole("alert");
    expect(screen.queryByRole("button", { name: /Try again/i })).not.toBeInTheDocument();
    // Only the standing offer on the file step — none added to the error.
    expect(screen.getAllByRole("button", { name: /Download a sample file/i })).toHaveLength(1);
  });

  it("marks the column a refused commit was about", async () => {
    // Defining a custom column happens before the row loop, so it fails the whole commit. Naming the
    // column is what makes that recoverable rather than a button that fails identically forever.
    vi.mocked(importApi.commitImport).mockRejectedValue(
      problem("CUSTOM_COLUMN_LIMIT_REACHED", { "columns[1]": "This mandate already has its 40 custom columns." }),
    );
    renderDialog();
    await choose();
    await userEvent.click(await screen.findByRole("button", { name: /Import 2 rows/i }));

    expect(await screen.findByText(/already has its 40 custom columns/i)).toBeInTheDocument();
  });

  it("points at the sample file when the assistant could not be reached", async () => {
    vi.mocked(importApi.previewImport).mockResolvedValue({
      ...preview,
      mappingSource: "headerMatcher",
    });
    renderDialog();
    await choose();

    expect(await screen.findByText(/could not be reached/i)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Download a sample file/i })).toBeInTheDocument();
  });

  it("does not push the sample file when every column already matched", async () => {
    vi.mocked(importApi.previewImport).mockResolvedValue({
      ...preview,
      mappingSource: "exactHeaders",
    });
    renderDialog();
    await choose();

    await screen.findByText(/every column matched by name/i);
    expect(screen.queryByRole("button", { name: /Download a sample file/i })).not.toBeInTheDocument();
  });

  it("says when every column matched by name, so nothing needed the assistant", async () => {
    vi.mocked(importApi.previewImport).mockResolvedValue({
      ...preview,
      mappingSource: "exactHeaders",
    });
    renderDialog();
    await choose();

    expect(await screen.findByText(/every column matched by name/i)).toBeInTheDocument();
  });

  it("offers the sample file before a file is chosen", async () => {
    // Optional, never required — but it is the path that costs no assistant call, so it is offered
    // where somebody unsure of the format will actually see it.
    renderDialog();

    await userEvent.click(screen.getByRole("button", { name: /Download a sample file/i }));

    await waitFor(() => expect(importApi.saveTemplate).toHaveBeenCalledWith("p1"));
  });

  it("holds the import while a new column has no name", async () => {
    renderDialog();
    await choose();

    await userEvent.clear(await screen.findByLabelText(/Name of the new column for "Ethnicity"/i));

    expect(screen.getByRole("button", { name: /Import 2 rows/i })).toBeDisabled();
    expect(screen.getByText(/Name the new column/i)).toBeInTheDocument();
  });

  describe("enrichment from LinkedIn", () => {
    const enrichBox = () => screen.findByRole("checkbox", { name: /okay with enriching/i });

    it("is ticked by default and asks the server to enrich", async () => {
      vi.mocked(importApi.previewImport).mockResolvedValue(withLinkedIn(2));
      renderDialog();
      await choose();

      expect(await enrichBox()).toBeChecked();
      expect(screen.getByText(/up to 2 profiles/i)).toBeInTheDocument();
      await userEvent.click(screen.getByRole("button", { name: /Import 2 rows/i }));

      await waitFor(() => expect(importApi.commitImport).toHaveBeenCalled());
      expect(vi.mocked(importApi.commitImport).mock.calls[0][3]).toBe(true);
    });

    it("sends no enrichment once the user unticks it", async () => {
      vi.mocked(importApi.previewImport).mockResolvedValue(withLinkedIn(2));
      renderDialog();
      await choose();

      await userEvent.click(await enrichBox());
      await userEvent.click(screen.getByRole("button", { name: /Import 2 rows/i }));

      await waitFor(() => expect(importApi.commitImport).toHaveBeenCalled());
      expect(vi.mocked(importApi.commitImport).mock.calls[0][3]).toBe(false);
    });

    it("is greyed out and unticked when the file has more links than one import enriches", async () => {
      vi.mocked(importApi.previewImport).mockResolvedValue(withLinkedIn(251));
      renderDialog();
      await choose();

      const box = await enrichBox();
      expect(box).toBeDisabled();
      expect(box).not.toBeChecked();
      expect(screen.getByText(/more than 250 LinkedIn links/i)).toBeInTheDocument();
      await userEvent.click(screen.getByRole("button", { name: /Import 2 rows/i }));

      await waitFor(() => expect(importApi.commitImport).toHaveBeenCalled());
      expect(vi.mocked(importApi.commitImport).mock.calls[0][3]).toBe(false);
    });

    it("is greyed out until a LinkedIn column is mapped", async () => {
      renderDialog();
      await choose();

      expect(await enrichBox()).toBeDisabled();
      expect(screen.getByText(/Map a LinkedIn column to enrich/i)).toBeInTheDocument();
    });

    it("is not offered at all where no provider answers", async () => {
      vi.mocked(importApi.previewImport).mockResolvedValue(
        withLinkedIn(2, { profilesOffered: false, companiesOffered: false }),
      );
      renderDialog();
      await choose();

      await screen.findByText("Organisation");
      expect(screen.queryByRole("checkbox", { name: /okay with enriching/i })).not.toBeInTheDocument();
    });

    it("warns before committing when the month's lookups would not cover the file", async () => {
      vi.mocked(importApi.previewImport).mockResolvedValue(withLinkedIn(20, { allowanceLeft: 5 }));
      renderDialog();
      await choose();

      expect(await screen.findByText(/Only 5 lookups are left this month/i)).toBeInTheDocument();
    });
  });
});
