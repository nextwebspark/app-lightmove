import { skipToken, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Button, Field, Input, Modal, Spinner, useToast } from "../../../components/ui";
import { FileDropzone } from "../../../components/ui/FileDropzone";
import { ApiRequestError } from "../../../lib/apiClient";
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
import {
  countOfParts,
  isBeingRead,
  READING_POLL_MS,
  readFailureOf,
  TEMPLATE_REFUSALS,
  templateFileRefusal,
  WORD_FILES,
  type TemplateRefusal,
} from "../lib/reportTemplates";
import { TemplateRefusalNotice, TemplateSummaryLines } from "./TemplateNotices";
import { confidentialReportsWording } from "../wording";

const LONGEST_NAME = 120;

type Stage =
  | { kind: "choose" }
  | { kind: "sending"; file: File }
  | { kind: "read"; file: File; templateId: string }
  | { kind: "refused"; file: File; refusal: TemplateRefusal };

function refusalOf(error: unknown): TemplateRefusal {
  const code = codeOf(error);
  const known = code ? TEMPLATE_REFUSALS[code] : undefined;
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
 * leaves it reading in the list, under any name typed here.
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
  const toast = useToast();
  const [stage, setStage] = useState<Stage>({ kind: "choose" });
  const [nameDraft, setNameDraft] = useState<string | null>(null);
  const templateId = stage.kind === "read" ? stage.templateId : null;
  const reading = useQuery({
    queryKey: reportTemplateKey(templateId ?? ""),
    queryFn: templateId ? ({ signal }) => getReportTemplate(templateId, signal) : skipToken,
    refetchInterval: (query) =>
      query.state.status !== "error" && isBeingRead(query.state.data?.readStatus) ? READING_POLL_MS : false,
  });
  const template = templateId ? reading.data : undefined;

  const upload = useMutation({ mutationFn: (file: File) => uploadReportTemplate(file) });
  const rename = useMutation({
    mutationFn: ({ id, name }: { id: string; name: string }) => changeReportTemplate(id, { name }),
    onSuccess: (renamed) => {
      queryClient.setQueryData(reportTemplateKey(renamed.id), renamed);
      void queryClient.invalidateQueries({ queryKey: REPORT_TEMPLATES_KEY, exact: true });
    },
  });

  const reset = () => {
    setStage({ kind: "choose" });
    setNameDraft(null);
    upload.reset();
    rename.reset();
  };

  const wantedName = template && nameDraft !== null && nameDraft.trim() !== "" ? nameDraft.trim() : null;
  const renamed = wantedName !== null && wantedName !== template?.name;

  const close = () => {
    const keepName = template && renamed && wantedName ? { id: template.id, name: wantedName } : null;
    reset();
    if (keepName) rename.mutate(keepName, { onError: (error) => toast.error(messageFor(error)) });
    void queryClient.invalidateQueries({ queryKey: REPORT_TEMPLATES_KEY, exact: true });
    onClose();
  };

  const finish = (id: string) => {
    reset();
    onReview(id);
  };

  const handleFile = (file: File) => {
    const refusal = templateFileRefusal(file);
    if (refusal) {
      setStage({ kind: "refused", file, refusal });
      return;
    }
    setStage({ kind: "sending", file });
    upload.mutate(file, {
      onSuccess: (uploaded) => {
        queryClient.setQueryData(reportTemplateKey(uploaded.id), uploaded);
        void queryClient.invalidateQueries({ queryKey: REPORT_TEMPLATES_KEY, exact: true });
        setStage({ kind: "read", file, templateId: uploaded.id });
      },
      onError: (error) => setStage({ kind: "refused", file, refusal: refusalOf(error) }),
    });
  };

  const handleReview = () => {
    if (!template) return;
    if (renamed && wantedName) {
      rename.mutate({ id: template.id, name: wantedName }, { onSuccess: () => finish(template.id) });
    } else {
      finish(template.id);
    }
  };

  const file = stage.kind === "choose" ? null : stage.file;
  const failed = template?.readStatus === "failed";
  const done = template?.readStatus === "read";
  const name = nameDraft ?? template?.name ?? "";

  return (
    <Modal
      open={open}
      onClose={close}
      title="Upload a report template"
      subtitle={confidentialReportsWording.text("uploadTemplateDialog.uploadYourFirmsReportLayout")}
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
            <Button size="md" loading={rename.isPending} disabled={!name.trim()} onClick={handleReview}>
              Review fields
            </Button>
          )}
        </div>
      }
    >
      {stage.kind === "choose" && (
        <>
          <FileDropzone
            accept={WORD_FILES}
            label="Choose a Word file"
            title="Drop a Word file here, or choose one"
            hint=".docx · up to 10 MB"
            onFile={handleFile}
          />
          <p className="mt-3 text-note text-u-text3">
            {confidentialReportsWording.text("uploadTemplateDialog.changedATemplateYouDownloaded")}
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
        <ReadSummary
          template={template}
          name={name}
          onName={setNameDraft}
          renameError={rename.error ? messageFor(rename.error) : undefined}
        />
      )}

      {failed && template && <TemplateRefusalNotice refusal={readFailureOf(template.readFailure)} className="mt-4" />}

      {stage.kind === "refused" && <TemplateRefusalNotice refusal={stage.refusal} className="mt-4" />}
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
        {confidentialReportsWording.text("uploadTemplateDialog.usuallyUnderAMinuteYou")}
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
  renameError: string | undefined;
}) {
  return (
    <div className="mt-4">
      <div className="type-heading text-u-text">
        {template.standardTags
          ? confidentialReportsWording.text("uploadTemplateDialog.readFromStandardsOwnTags")
          : confidentialReportsWording.text("uploadTemplateDialog.wellFill", {
            countOfParts: countOfParts(template.filled),
          })}
      </div>
      <TemplateSummaryLines template={template} showToConfirm={false} className="mt-2 flex-col" />
      {template.unconfirmed > 0 && (
        <div className="mt-3 flex gap-2 rounded-u-control border border-u-inferred/35 bg-u-inferred-tint px-3 py-2.5 text-note text-u-text2">
          <span aria-hidden="true" className="text-u-inferred">
            ✧
          </span>
          <span>
            {confidentialReportsWording.text("uploadTemplateDialog.toConfirmBeforeResearchersCan", {
              countOfParts: countOfParts(template.unconfirmed),
            })}
          </span>
        </div>
      )}
      <div className="mt-4">
        <Field
          label="Name"
          hint={confidentialReportsWording.text("uploadTemplateDialog.whatResearchersSeeWhenThey")}
          error={renameError}
        >
          <Input value={name} maxLength={LONGEST_NAME} onChange={(event) => onName(event.target.value)} />
        </Field>
      </div>
    </div>
  );
}
