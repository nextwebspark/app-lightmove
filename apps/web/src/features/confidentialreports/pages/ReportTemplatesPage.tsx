import { useMutation, useQuery } from "@tanstack/react-query";
import { Link, useNavigate } from "react-router-dom";
import { ICONS } from "../../../components/layout/Icon";
import { PageHeader } from "../../../components/layout/PageHeader";
import { ActionMenu, MenuItem } from "../../../components/ui/ActionMenu";
import { LinesSkeleton, useToast } from "../../../components/ui";
import { formatInstantDate } from "../../../lib/datetime";
import { messageFor } from "../../../lib/errorCodes";
import { saveBlob } from "../../../lib/saveBlob";
import * as reportSettingsApi from "../api/reportSettingsApi";
import { REPORT_TEMPLATES_PATH } from "./StandardBrandingPage";

const STANDARD_PATH = `${REPORT_TEMPLATES_PATH}/standard`;

/**
 * Settings → Confidential report templates (`SettingsReportTemplates.dc.html`, the list): the Word layouts a
 * confidential report on a candidate is written in. Standard is built in, so reports work before anything is uploaded;
 * the row opens its branding, and its ⋯ downloads it as a tagged Word file to start a firm's own template from.
 */
export function ReportTemplatesPage() {
  const navigate = useNavigate();
  const toast = useToast();
  const settings = useQuery({
    queryKey: reportSettingsApi.REPORT_SETTINGS_KEY,
    queryFn: ({ signal }) => reportSettingsApi.getReportSettings(signal),
  });
  const startingPoint = useMutation({
    mutationFn: () => reportSettingsApi.downloadStandardStartingPoint(),
    onSuccess: (blob) => saveBlob(blob, "Standard confidential report.docx"),
    onError: (error) => toast.error(messageFor(error)),
  });

  return (
    <>
      <PageHeader
        title="Confidential report templates"
        subtitle="The Word layouts your confidential reports on candidates are written in. Researchers create one from a candidate's Assessment tab. Standard is built in, so reports work before you upload anything."
      />
      {settings.isError ? (
        <p className="text-note text-u-text3">{messageFor(settings.error)}</p>
      ) : settings.isPending ? (
        <LinesSkeleton />
      ) : (
        <div
          role="table"
          aria-label="Confidential report templates"
          className="rounded-u-card border border-u-border bg-u-raised"
        >
          <div
            role="row"
            className="grid grid-cols-[minmax(0,1fr)_76px_100px_32px] gap-3 border-b border-u-border px-3.5 py-2 type-summary-label text-u-text3"
          >
            <span role="columnheader">Template</span>
            <span role="columnheader">Status</span>
            <span role="columnheader">Updated</span>
            <span />
          </div>
          <div role="row" className="grid grid-cols-[minmax(0,1fr)_76px_100px_32px] items-center gap-3 px-3.5 py-3">
            <span role="cell" className="min-w-0">
              <Link to={STANDARD_PATH} className="block min-w-0 text-start">
                <span className="flex min-w-0 items-center gap-2">
                  <span className="truncate text-body font-medium text-u-text">Standard</span>
                  <span className="rounded-sm bg-u-surface px-1.5 py-0.5 type-tag text-u-text3 ring-1 ring-u-border">
                    Built in
                  </span>
                  <span className="rounded-sm bg-u-accent-tint px-1.5 py-0.5 type-tag text-u-accent">Default</span>
                </span>
                <span className="mt-0.5 block truncate text-note text-u-text3">
                  Uncava's layout in your branding: your logo, accent colour and contact
                </span>
              </Link>
            </span>
            <span role="cell">
              <span className="rounded-sm bg-u-direct-tint px-1.5 py-0.5 type-tag text-u-direct">Ready</span>
            </span>
            <span role="cell" className="font-mono text-note text-u-text3">
              {formatInstantDate(settings.data.updatedAt) ?? "—"}
            </span>
            <span role="cell">
              <ActionMenu label="Actions for Standard">
                {(close) => (
                  <>
                    <MenuItem
                      icon={ICONS.pencil}
                      onSelect={() => {
                        close();
                        navigate(STANDARD_PATH);
                      }}
                    >
                      Branding
                    </MenuItem>
                    <MenuItem
                      icon={ICONS.download}
                      disabled={startingPoint.isPending}
                      onSelect={() => {
                        close();
                        startingPoint.mutate();
                      }}
                    >
                      Download as a starting point
                    </MenuItem>
                  </>
                )}
              </ActionMenu>
            </span>
          </div>
        </div>
      )}
    </>
  );
}
