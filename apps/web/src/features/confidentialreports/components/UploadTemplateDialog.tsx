import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState, type ReactNode } from "react";
import { Button, Field, Input, Modal, Spinner } from "../../../components/ui";
import { FileDropzone } from "../../../components/ui/FileDropzone";
import { ApiRequestError } from "../../../lib/apiClient";
import { cn } from "../../../lib/cn";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import { formatBytes } from "../../candidates/lib/documents";
import {
  changeReportTemplate,
  getReportTemplate,
  REPORT_TEMPLATES_KEY,
  reportTemplateKey,
  uploadReportTemplate,
} from "../api/reportTemplatesApi";
import type { ReportTemplate } from "../api/types";
import { countOfParts, isBeingRead, notUnderstoodOf, readFailureOf } from "../lib/reportTemplates";

const POLL_MS = 1500;
const LONGEST_NAME = 120;
const MOST_BYTES = 10 * 1024 * 1024;

type Stage =
  | { kind: "choose" }
  | { kind: "sending"; file: File }
  | { kind: "read"; file: File; templateId: string }
  | { kind: "refused"; file: File | null; title: string; line: string };

const TOO_LARGE = {
  title: "This file is over 10 MB",
  line: "Most of a template's size is its pictures. In Word, compress them (File › Compress Pictures) and upload the file again.",
};

const REFUSALS: Partial<Record<string, { title: string; line: string }>> = {
  REPORT_TEMPLATE_TOO_LARGE: TOO_LARGE,
  REPORT_TEMPLATE_NOT_WORD: {
    title: "Upload the Word version of this template",
    line: "A PDF can't be filled in. Open the template in Word and save it as a Word Document (.docx), or ask whoever made it for the Word file.",
  },
  REPORT_TEMPLATE_HAS_MACROS: {
    title: "This file contains macros",
    line: "Uncava doesn't take Word files with macros. In Word, save a copy as a Word Document (.docx) and upload that.",
  },
};

function refusalOf(error: unknown): { title: string; line: string } {
  const known = REFUSALS[codeOf(error) ?? ""];
  if (known) return known;
  const tags = error instanceof ApiRequestError ? (error.problem.tags ?? []) : [];
  const line = messageFor(error);
  return {
    title: "This template couldn't be uploaded",
    line: tags.length > 0 ? `${line} ${tags.map((tag) => `{{${tag}}}`).join(", ")}` : line,
  };
}

/**
 * Upload a confidential report template (`SettingsReportTemplatesDialogs.dc.html`): a Word file is checked, then read
 * once while the dialog follows it, and lands as a Draft whose flagged parts the field review page confirms. Closing
 * leaves it reading in the list.
 */
export function UploadTemplateDialog({
  open,
  onClose,
  onReview,
}: {
  open: boolean;
  onClose: () => void;
  onReview: (templateId: string) => void;
}) {
  const queryClient = useQueryClient();
  const [stage, setStage] = useState<Stage>({ kind: "choose" });
  const [name, setName] = useState<string | null>(null);
  const templateId = stage.kind === "read" ? stage.templateId : null;
  const reading = useQuery({
    queryKey: reportTemplateKey(templateId ?? "none"),
    queryFn: ({ signal }) => getReportTemplate(templateId ?? "", signal),
    enabled: templateId !== null,
    refetchInterval: (query) => (isBeingRead(query.state.data?.readStatus) ? POLL_MS : false),
  });
  const template = templateId ? reading.data : undefined;

  const upload = useMutation({
    mutationFn: (file: File) => uploadReportTemplate(file),
    onSuccess: (uploaded, file) => {
      queryClient.setQueryData(reportTemplateKey(uploaded.id), uploaded);
      void queryClient.invalidateQueries({ queryKey: REPORT_TEMPLATES_KEY, exact: true });
      setName(uploaded.name);
      setStage({ kind: "read", file, templateId: uploaded.id });
    },
    onError: (error, file) => setStage({ kind: "refused", file, ...refusalOf(error) }),
  });
  const rename = useMutation({
    mutationFn: ({ id, newName }: { id: string; newName: string }) => changeReportTemplate(id, { name: newName }),
    onSuccess: (renamed) => {
      queryClient.setQueryData(reportTemplateKey(renamed.id), renamed);
      void queryClient.invalidateQueries({ queryKey: REPORT_TEMPLATES_KEY, exact: true });
      finish(renamed.id);
    },
  });

  const reset = () => {
    setStage({ kind: "choose" });
    setName(null);
    upload.reset();
    rename.reset();
  };

  const close = () => {
    reset();
    void queryClient.invalidateQueries({ queryKey: REPORT_TEMPLATES_KEY, exact: true });
    onClose();
  };

  const finish = (id: string) => {
    reset();
    onReview(id);
  };

  const handleFile = (file: File) => {
    if (file.size > MOST_BYTES) {
      setStage({ kind: "refused", file, ...TOO_LARGE });
      return;
    }
    setStage({ kind: "sending", file });
    upload.mutate(file);
  };

  const handleReview = () => {
    if (!template) return;
    const wanted = (name ?? template.name).trim();
    if (wanted && wanted !== template.name) {
      rename.mutate({ id: template.id, newName: wanted });
    } else {
      finish(template.id);
    }
  };

  const file = stage.kind === "choose" ? null : stage.file;
  const failed = template?.readStatus === "failed";
  const done = template?.readStatus === "read";
  const nameValue = name ?? template?.name ?? "";

  return (
    <Modal
      open={open}
      onClose={close}
      title="Upload a report template"
      subtitle="Upload your firm's report layout as it is: example text and empty boxes are fine. Uncava reads where each part goes, and you check it before anyone can use it."
      footer={
        <div className="flex justify-end gap-2">
          <Button variant="secondary" size="md" onClick={close}>
            Close
          </Button>
          {stage.kind === "refused" && (
            <Button size="md" onClick={reset}>
              Choose another file
            </Button>
          )}
          {failed && template && (
            <Button size="md" onClick={() => finish(template.id)}>
              Open the template
            </Button>
          )}
          {done && (
            <Button size="md" loading={rename.isPending} disabled={!nameValue.trim()} onClick={handleReview}>
              Review fields
            </Button>
          )}
        </div>
      }
    >
      {stage.kind === "choose" && (
        <>
          <FileDropzone
            accept=".docx,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            label="Choose a Word file"
            title="Drop a Word file here, or choose one"
            hint=".docx · up to 10 MB"
            onFile={handleFile}
          />
          <p className="mt-3 text-note text-u-text3">
            Changed a template you downloaded from here? Upload it back: its tags are used as they are, without reading it
            again.
          </p>
        </>
      )}

      {file && (
        <div className="flex items-center gap-2 rounded-u-control border border-u-border bg-u-raised px-3 py-2">
          <span className="min-w-0 flex-1 truncate text-body font-medium text-u-text">{file.name}</span>
          <span className="font-mono text-meta text-u-text3">{formatBytes(file.size)}</span>
        </div>
      )}

      {(stage.kind === "sending" || (template && isBeingRead(template.readStatus))) && (
        <ReadingSteps template={template} />
      )}

      {done && template && (
        <ReadSummary template={template} name={nameValue} onName={setName} renameError={rename.error} />
      )}

      {failed && template && (
        <Refusal {...readFailureOf(template.readFailure)} />
      )}

      {stage.kind === "refused" && <Refusal title={stage.title} line={stage.line} />}
    </Modal>
  );
}

const STEPS = [
  "Checking the file",
  "Reading the layout: tables, text boxes, headers and footers",
  "Matching each part to what Uncava knows about a candidate",
  "Drawing a sample with a fictional candidate",
];

/** Where the reading has got to: checked once uploaded, read and matched by the worker, drawn once it is kept. */
function ReadingSteps({ template }: { template: ReportTemplate | undefined }) {
  const active = !template ? 0 : template.readStatus === "queued" ? 1 : 2;
  return (
    <div role="status" className="mt-4">
      <div className="text-body font-medium text-u-text">Reading your template…</div>
      <ol className="mt-3 flex flex-col gap-2">
        {STEPS.map((label, index) => (
          <li key={label} className="flex items-center gap-2.5">
            {index < active ? (
              <span aria-hidden="true" className="grid size-4 place-items-center text-meta font-bold text-u-direct">
                ✓
              </span>
            ) : index === active ? (
              <span aria-hidden="true" className="grid size-4 place-items-center">
                <Spinner />
              </span>
            ) : (
              <span aria-hidden="true" className="size-4 rounded-full border border-u-border-strong" />
            )}
            <span className={index > active ? "text-body text-u-text3" : "text-body text-u-text"}>{label}</span>
          </li>
        ))}
      </ol>
      <p className="mt-3 text-note text-u-text3">
        Usually under a minute. You can close this: the template waits in the list as a Draft.
      </p>
    </div>
  );
}

function ReadSummary({
  template,
  name,
  onName,
  renameError,
}: {
  template: ReportTemplate;
  name: string;
  onName: (name: string) => void;
  renameError: unknown;
}) {
  const notUnderstood = notUnderstoodOf(template);
  return (
    <div className="mt-4">
      <div className="type-heading text-u-text">
        {template.standardTags ? "Read from Standard's own tags" : `We'll fill ${countOfParts(template.filled)}`}
      </div>
      <ul className="mt-2 flex flex-col gap-1.5">
        {!template.standardTags && (
          <SummaryLine tone="direct">
            {countOfParts(template.filled)} filled from the CV, the record and the assessment
          </SummaryLine>
        )}
        {notUnderstood > 0 && (
          <SummaryLine tone="offlimits">
            {countOfParts(notUnderstood)} not understood, kept as the template has {notUnderstood === 1 ? "it" : "them"}
          </SummaryLine>
        )}
        {template.taggedByHand && !template.standardTags && (
          <SummaryLine tone="neutral">Its own tags are used as they are</SummaryLine>
        )}
      </ul>
      {template.unconfirmed > 0 && (
        <div className="mt-3 flex gap-2 rounded-u-control border border-u-inferred/35 bg-u-inferred-tint px-3 py-2.5 text-note text-u-text2">
          <span aria-hidden="true" className="text-u-inferred">
            ✧
          </span>
          <span>
            {countOfParts(template.unconfirmed)} to confirm before researchers can use it. Review the fields to see what
            fills each part.
          </span>
        </div>
      )}
      <div className="mt-4">
        <Field
          label="Name"
          hint="What researchers see when they pick a template."
          error={renameError ? messageFor(renameError) : undefined}
        >
          <Input value={name} maxLength={LONGEST_NAME} onChange={(event) => onName(event.target.value)} />
        </Field>
      </div>
    </div>
  );
}

const DOT_TONES = {
  direct: "bg-u-direct",
  offlimits: "bg-u-offlimits",
  neutral: "bg-u-text3",
} as const;

function SummaryLine({ tone, children }: { tone: keyof typeof DOT_TONES; children: ReactNode }) {
  return (
    <li className="flex items-center gap-2 text-body text-u-text2">
      <span aria-hidden="true" className={cn("size-[7px] flex-none rounded-full", DOT_TONES[tone])} />
      {children}
    </li>
  );
}

function Refusal({ title, line }: { title: string; line: string }) {
  return (
    <div role="alert" className="mt-4 rounded-u-control border border-u-offlimits/40 bg-u-offlimits-tint px-3 py-2.5">
      <div className="text-body font-medium text-u-text">{title}</div>
      <div className="mt-1 text-note text-u-text2">{line}</div>
    </div>
  );
}
