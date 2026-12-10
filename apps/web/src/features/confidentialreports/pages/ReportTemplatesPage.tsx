import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState, type ChangeEvent, type ReactNode } from "react";
import { Link, useNavigate } from "react-router-dom";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { PageHeader } from "../../../components/layout/PageHeader";
import { ActionMenu, MenuItem } from "../../../components/ui/ActionMenu";
import { Button, LinesSkeleton, useToast } from "../../../components/ui";
import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { cn } from "../../../lib/cn";
import { formatInstantDate } from "../../../lib/datetime";
import { messageFor } from "../../../lib/errorCodes";
import { saveBlob } from "../../../lib/saveBlob";
import * as reportSettingsApi from "../api/reportSettingsApi";
import * as reportTemplatesApi from "../api/reportTemplatesApi";
import type { ReportTemplateSummary } from "../api/types";
import { TemplatePill, TemplateStatusPill } from "../components/TemplatePills";
import { UploadTemplateDialog } from "../components/UploadTemplateDialog";
import { WaitingDot } from "../components/WaitingDot";
import {
  countOfParts,
  isBeingRead,
  READING_POLL_MS,
  reviewPathOf,
  STANDARD_PATH,
  statusLineOf,
  templateFileRefusal,
  WORD_FILES,
} from "../lib/reportTemplates";
import { failureToShow, pollingWhile } from "../lib/polling";

const ROW =
  "grid grid-cols-[minmax(0,1fr)_76px_32px] items-center gap-3 px-3.5 md:grid-cols-[minmax(0,1fr)_76px_100px_32px]";

/**
 * Settings → Confidential report templates (`SettingsReportTemplates.dc.html`, the list): Standard first, built in,
 * then the workspace's own. Each row opens its template; its ⋯ holds the rest, with a dot while a draft waits on you.
 */
export function ReportTemplatesPage() {
  const navigate = useNavigate();
  const toast = useToast();
  const queryClient = useQueryClient();
  const [uploading, setUploading] = useState(false);
  const [deleting, setDeleting] = useState<ReportTemplateSummary | null>(null);
  const [replacing, setReplacing] = useState<ReportTemplateSummary | null>(null);
  const replaceInput = useRef<HTMLInputElement>(null);
  const settings = useQuery({
    queryKey: reportSettingsApi.REPORT_SETTINGS_KEY,
    queryFn: ({ signal }) => reportSettingsApi.getReportSettings(signal),
  });
  const templates = useQuery({
    queryKey: reportTemplatesApi.REPORT_TEMPLATES_KEY,
    queryFn: ({ signal }) => reportTemplatesApi.listReportTemplates(signal),
    refetchInterval: pollingWhile<ReportTemplateSummary[]>(
      (list) => list?.some((each) => isBeingRead(each.readStatus)) ?? false,
      READING_POLL_MS,
    ),
  });

  const refreshList = () =>
    queryClient.invalidateQueries({ queryKey: reportTemplatesApi.REPORT_TEMPLATES_KEY, exact: true });
  const startingPoint = useMutation({
    mutationFn: () => reportSettingsApi.downloadStandardStartingPoint(),
    onSuccess: (blob) => saveBlob(blob, "Standard confidential report.docx"),
    onError: (error) => toast.error(messageFor(error)),
  });
  const makeDefault = useMutation({
    mutationFn: ({ id }: { id: string | null; name: string }) => reportTemplatesApi.makeDefaultTemplate(id),
    onSuccess: (_, { name }) => {
      void queryClient.invalidateQueries({ queryKey: reportTemplatesApi.REPORT_TEMPLATES_KEY });
      toast(`${name} is now the default for new reports`);
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const tagged = useMutation({
    mutationFn: (template: ReportTemplateSummary) => reportTemplatesApi.downloadTaggedTemplate(template.id),
    onSuccess: (blob, template) => saveBlob(blob, `${template.name} (tagged).docx`),
    onError: (error) => toast.error(messageFor(error)),
  });
  const replace = useMutation({
    mutationFn: ({ template, file }: { template: ReportTemplateSummary; file: File }) =>
      reportTemplatesApi.replaceTemplateFile(template.id, file),
    onSuccess: (replaced) => {
      queryClient.setQueryData(reportTemplatesApi.reportTemplateKey(replaced.id), replaced);
      void refreshList();
      navigate(reviewPathOf(replaced.id));
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const remove = useMutation({
    mutationFn: (template: ReportTemplateSummary) => reportTemplatesApi.deleteReportTemplate(template.id),
    onSuccess: (_, template) => {
      setDeleting(null);
      queryClient.removeQueries({ queryKey: reportTemplatesApi.reportTemplateKey(template.id) });
      void refreshList();
      toast(`${template.name} deleted. Reports already created from it stay in Documents.`);
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  const handleReplaceFile = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file || !replacing) return;
    const refusal = templateFileRefusal(file);
    if (refusal) {
      toast.error(`${refusal.title}. ${refusal.line}`);
      return;
    }
    replace.mutate({ template: replacing, file });
  };

  const uploaded = templates.data ?? [];
  const standardIsDefault = !uploaded.some((template) => template.isDefault);
  const failure = failureToShow(settings) ?? failureToShow(templates);

  return (
    <>
      <PageHeader
        title="Confidential report templates"
        subtitle="The Word layouts your confidential reports on candidates are written in. Researchers create one from a candidate's Assessment tab, in the default unless they pick another. Standard is built in, so reports work before you upload anything."
        action={
          <Button size="sm" className="whitespace-nowrap" onClick={() => setUploading(true)}>
            <Icon d={ICONS.uploadCloud} size={14} />
            Upload template
          </Button>
        }
      />
      <input
        ref={replaceInput}
        type="file"
        accept={WORD_FILES}
        aria-label="Choose the new Word file"
        className="hidden"
        onChange={handleReplaceFile}
      />
      {failure ? (
        <p className="text-note text-u-text3">{messageFor(failure)}</p>
      ) : settings.isPending || templates.isPending ? (
        <LinesSkeleton />
      ) : (
        <>
          <div
            role="table"
            aria-label="Confidential report templates"
            className="rounded-u-card border border-u-border bg-u-raised"
          >
            <div role="row" className={cn(ROW, "border-b border-u-border py-2 type-summary-label text-u-text3")}>
              <span role="columnheader">Template</span>
              <span role="columnheader">Status</span>
              <span role="columnheader" className="hidden md:block">
                Updated
              </span>
              <span />
            </div>
            <TemplateRow
              to={STANDARD_PATH}
              name="Standard"
              pills={
                <>
                  <TemplatePill tone="neutral">Built in</TemplatePill>
                  {standardIsDefault && <TemplatePill tone="accent">Default</TemplatePill>}
                </>
              }
              line="Uncava's layout in your branding: your logo, accent colour and contact"
              status="ready"
              updated={formatInstantDate(settings.data?.updatedAt ?? null) ?? "—"}
              last={uploaded.length === 0}
              menu={
                <ActionMenu label="Actions for Standard">
                  {(close) => (
                    <>
                      {!standardIsDefault && (
                        <MenuItem
                          icon={ICONS.star}
                          onSelect={() => {
                            close();
                            makeDefault.mutate({ id: null, name: "Standard" });
                          }}
                        >
                          Make default
                        </MenuItem>
                      )}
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
              }
            />
            {uploaded.map((template, index) => {
              const draft = template.status === "draft";
              const waits = draft && (template.unconfirmed > 0 || template.readStatus === "failed");
              const unread = isBeingRead(template.readStatus) || template.readStatus === "failed";
              return (
                <TemplateRow
                  key={template.id}
                  to={reviewPathOf(template.id)}
                  name={template.name}
                  pills={template.isDefault && <TemplatePill tone="accent">Default</TemplatePill>}
                  line={statusLineOf(template)}
                  status={template.status}
                  updated={formatInstantDate(template.updatedAt) ?? "—"}
                  last={index === uploaded.length - 1}
                  menu={
                    <span className="relative block">
                      <ActionMenu
                        label={waits ? `Actions for ${template.name} — it needs you` : `Actions for ${template.name}`}
                      >
                        {(close) => (
                          <>
                            {(draft || template.isDefault) && (
                              <p className="border-b border-u-border px-2 pb-2 pt-1 text-meta text-u-text3">
                                {menuHeadOf(template)}
                              </p>
                            )}
                            {!draft && !template.isDefault && (
                              <MenuItem
                                icon={ICONS.star}
                                onSelect={() => {
                                  close();
                                  makeDefault.mutate({ id: template.id, name: template.name });
                                }}
                              >
                                Make default
                              </MenuItem>
                            )}
                            <MenuItem
                              icon={ICONS.checklist}
                              onSelect={() => {
                                close();
                                navigate(reviewPathOf(template.id));
                              }}
                            >
                              Review fields
                            </MenuItem>
                            <MenuItem
                              icon={ICONS.download}
                              disabled={unread}
                              onSelect={() => {
                                close();
                                tagged.mutate(template);
                              }}
                            >
                              Download tagged template
                            </MenuItem>
                            <MenuItem
                              icon={ICONS.uploadCloud}
                              onSelect={() => {
                                close();
                                setReplacing(template);
                                replaceInput.current?.click();
                              }}
                            >
                              Replace file
                            </MenuItem>
                            <MenuItem
                              icon={ICONS.trash}
                              tone="danger"
                              onSelect={() => {
                                close();
                                setDeleting(template);
                              }}
                            >
                              Delete
                            </MenuItem>
                          </>
                        )}
                      </ActionMenu>
                      {waits && <WaitingDot />}
                    </span>
                  }
                />
              );
            })}
          </div>
          <p className="mt-2.5 font-mono text-note text-u-text3">
            A report already created keeps the template it was made in. Replacing or deleting a template changes only
            reports created after.
          </p>
        </>
      )}

      <UploadTemplateDialog
        open={uploading}
        onClose={() => setUploading(false)}
        onReview={(id) => {
          setUploading(false);
          navigate(reviewPathOf(id));
        }}
      />
      <ConfirmDialog
        open={deleting !== null}
        title={`Delete “${deleting?.name ?? ""}”?`}
        confirmLabel="Delete template"
        pending={remove.isPending}
        onConfirm={() => {
          if (deleting) remove.mutate(deleting);
        }}
        onClose={() => setDeleting(null)}
      >
        {deleting?.isDefault && (
          <span className="mb-2 block text-body text-u-text">It's the default. New reports go back to Standard.</span>
        )}
        Researchers can no longer create reports in it. Reports already created from it stay in each candidate's
        Documents, unchanged. This can't be undone.
      </ConfirmDialog>
    </>
  );
}

function menuHeadOf(template: ReportTemplateSummary): string {
  if (template.status !== "draft") return "The default for new reports";
  if (isBeingRead(template.readStatus)) return "Draft: being read";
  if (template.readStatus === "failed") return "Draft: read it again, or replace the file";
  return template.unconfirmed > 0
    ? `Draft: confirm ${countOfParts(template.unconfirmed)} before researchers can use it`
    : "Draft: ready to publish";
}

function TemplateRow({
  to,
  name,
  pills,
  line,
  status,
  updated,
  last,
  menu,
}: {
  to: string;
  name: string;
  pills: ReactNode;
  line: string;
  status: ReportTemplateSummary["status"];
  updated: string;
  last: boolean;
  menu: ReactNode;
}) {
  return (
    <div role="row" className={cn(ROW, "py-3", !last && "border-b border-u-border")}>
      <span role="cell" className="min-w-0">
        <Link to={to} className="block min-w-0 text-start">
          <span className="flex min-w-0 items-center gap-2">
            <span className="truncate text-body font-medium text-u-text">{name}</span>
            {pills}
          </span>
          <span className="mt-0.5 block truncate text-note text-u-text3">{line}</span>
        </Link>
      </span>
      <span role="cell">
        <TemplateStatusPill status={status} />
      </span>
      <span role="cell" className="hidden font-mono text-note text-u-text3 md:block">
        {updated}
      </span>
      <span role="cell">{menu}</span>
    </div>
  );
}
