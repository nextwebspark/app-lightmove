import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, FormError, Modal, Select } from "../../../components/ui";
import { useRadioGroupKeys } from "../../../components/ui/useRadioGroupKeys";
import { cn } from "../../../lib/cn";
import { formatInstantDate } from "../../../lib/format";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import { uploadDocument } from "../../candidates/api/documentsApi";
import type { PersonDocument } from "../../candidates/api/types";
import { CV_ACCEPT } from "../../candidates/lib/documents";
import { usePersonDocuments } from "../../candidates/lib/usePersonDocuments";
import { listReportTemplates, REPORT_TEMPLATES_KEY } from "../api/reportTemplatesApi";
import {
  initialTemplateOf,
  startPayloadOf,
  templateOptionsOf,
  type TemplateChoice,
  type TemplateKey,
} from "../lib/templatePicker";
import type { ConfidentialReportActions } from "../lib/useConfidentialReport";
import { confidentialReportsWording } from "../wording";

const NO_CV = "";

interface CvOption {
  versionId: string;
  label: string;
}

/**
 * Create confidential report (`PositionConfidentialReport.dc.html`, the create dialog): the template — Standard or a
 * published one of the firm's, the default unless another is asked for — and the CV the draft reads: the primary
 * CV's latest file unless another is chosen, or none, when the record fills the career.
 */
export function CreateConfidentialReportDialog({
  open,
  candidateName,
  positionTitle,
  actions,
  preferredCvVersionId,
  templateChoice,
  onClose,
}: {
  open: boolean;
  candidateName: string;
  positionTitle: string;
  actions: ConfidentialReportActions;
  /** The CV the last draft read, offered again on a retry; undefined picks the primary CV. */
  preferredCvVersionId?: string | null;
  templateChoice?: TemplateChoice;
  onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const { documents, refresh } = usePersonDocuments(actions.scope, open);
  const templates = useQuery({
    queryKey: REPORT_TEMPLATES_KEY,
    queryFn: ({ signal }) => listReportTemplates(signal),
    enabled: open,
  });
  const templateOptions = templateOptionsOf(templates.data ?? []);
  const [pickedTemplate, setPickedTemplate] = useState<TemplateKey | null>(null);
  const stillReady = templateOptions.some((option) => option.ready && option.key === pickedTemplate);
  const template = stillReady && pickedTemplate ? pickedTemplate : initialTemplateOf(templateOptions, templateChoice);
  const templateKeys = useRadioGroupKeys(
    templateOptions.filter((option) => option.ready).map((option) => option.key),
    template,
    setPickedTemplate,
  );
  const options = cvOptionsOf(documents.data ?? []);
  const [chosen, setChosen] = useState<string | null>(null);
  const cvVersionId = chosen ?? defaultCvOf(options, documents.data ?? [], preferredCvVersionId);
  const fileInput = useRef<HTMLInputElement>(null);

  // A new document always: a same-named file of another category took the CV as its next version, still not a CV.
  const upload = useMutation({
    mutationFn: (file: File) => uploadDocument(actions.scope, file, { category: "cv", asNewDocument: true }),
    onSuccess: () => refresh(),
  });
  // Chosen only while the dialog is still open: an upload answering after it closed chose the CV for the next draft.
  const handleUpload = (file: File) =>
    upload.mutate(file, { onSuccess: (uploaded) => setChosen(uploaded.document.versions[0]?.id ?? null) });

  const forget = () => {
    upload.reset();
    setChosen(null);
    setPickedTemplate(null);
  };

  const handleStart = () =>
    actions.start.mutate(startPayloadOf(template, cvVersionId || null), {
      onSuccess: () => {
        forget();
        onClose();
      },
      onError: (failure) => {
        const code = codeOf(failure);
        if (code !== "CONFIDENTIAL_REPORT_TEMPLATE_UNAVAILABLE" && code !== "NOT_FOUND") return;
        setPickedTemplate(null);
        void queryClient.invalidateQueries({ queryKey: REPORT_TEMPLATES_KEY });
      },
    });

  const handleClose = () => {
    actions.start.reset();
    forget();
    onClose();
  };

  const error =
    documents.error ?? (templates.data ? null : templates.error) ?? actions.start.error ?? upload.error;

  return (
    <Modal
      open={open}
      onClose={handleClose}
      title="Create confidential report"
      subtitle={confidentialReportsWording.text("createConfidentialReportDialog.forOnYouCheckEvery", {
        candidateName,
        positionTitle,
      })}
      className="md:w-[500px]"
      footer={
        <div className="flex w-full flex-wrap items-center justify-end gap-2">
          <span className="me-auto font-mono text-meta text-u-text3">
            {confidentialReportsWording.text("createConfidentialReportDialog.seenByYourTeamOnly")}
          </span>
          <Button variant="secondary" onClick={handleClose}>
            Cancel
          </Button>
          <Button
            onClick={handleStart}
            loading={actions.start.isPending}
            disabled={!documents.isSuccess || templates.data === undefined || upload.isPending}
          >
            Start draft
          </Button>
        </div>
      }
    >
      <div className="pb-1">
        <span id="cr-template-label" className="mb-1.5 block font-mono type-micro-label text-u-text3">
          Template
        </span>
        <div
          role="radiogroup"
          aria-labelledby="cr-template-label"
          ref={templateKeys.ref}
          onKeyDown={templateKeys.onKeyDown}
          className="grid gap-1.5"
        >
          {templateOptions.map((option) => {
            const on = option.key === template;
            const className = cn(
              "flex w-full items-start gap-2.5 rounded-lg border px-3 py-2.5 text-start",
              on ? "border-u-accent bg-u-accent-tint" : "border-u-border bg-u-surface",
              !option.ready && "cursor-not-allowed opacity-60",
            );
            const body = (
              <>
                <span
                  aria-hidden="true"
                  className={cn(
                    "mt-0.5 size-3.5 flex-none rounded-full bg-u-surface",
                    on ? "border-4 border-u-accent-solid" : "border border-u-border-strong",
                  )}
                />
                <span className="min-w-0 flex-1">
                  <span className="flex items-center gap-1.5 text-note font-semibold text-u-text">
                    {option.name}
                    {option.isDefault && (
                      <span className="rounded-sm bg-u-raised px-1.5 py-px font-mono text-eyebrow font-bold uppercase tracking-wide text-u-text3">
                        Default
                      </span>
                    )}
                  </span>
                  <span className="mt-0.5 block font-mono text-meta text-u-text3">{option.meta}</span>
                </span>
              </>
            );
            return option.ready ? (
              <button
                key={option.key}
                type="button"
                role="radio"
                aria-checked={on}
                tabIndex={on ? 0 : -1}
                onClick={() => setPickedTemplate(option.key)}
                className={className}
              >
                {body}
              </button>
            ) : (
              <div key={option.key} role="radio" aria-checked={false} aria-disabled="true" className={className}>
                {body}
              </div>
            );
          })}
        </div>

        {options.length > 0 ? (
          <label className="mt-4 block">
            <span className="mb-1.5 block font-mono type-micro-label text-u-text3">CV</span>
            <Select
              aria-label="CV"
              value={cvVersionId}
              onChange={(event) => setChosen(event.target.value)}
              className="text-note"
            >
              {options.map((option) => (
                <option key={option.versionId} value={option.versionId}>
                  {option.label}
                </option>
              ))}
              <option value={NO_CV}>No CV — from the record alone</option>
            </Select>
          </label>
        ) : (
          documents.isSuccess && (
            <div
              role="note"
              className="mt-4 flex gap-2 rounded-u-control border border-u-signal/40 bg-u-signal-tint px-3 py-2.5"
            >
              <Icon d={ICONS.warning} size={14} className="mt-px flex-none text-u-signal" />
              <span className="flex-1 text-meta text-u-text2">
                {confidentialReportsWording.text("createConfidentialReportDialog.noCvOnFileCareer")}
              </span>
              <button
                type="button"
                disabled={upload.isPending}
                onClick={() => fileInput.current?.click()}
                className="flex-none self-center text-meta font-semibold text-u-accent hover:underline disabled:opacity-50"
              >
                {upload.isPending ? "Uploading…" : "Upload a CV"}
              </button>
              <input
                ref={fileInput}
                type="file"
                hidden
                aria-label="CV file"
                accept={CV_ACCEPT}
                onChange={(event) => {
                  const file = event.target.files?.[0];
                  if (file) handleUpload(file);
                  event.target.value = "";
                }}
              />
            </div>
          )
        )}

        <p className="mt-3.5 text-meta text-u-text3">
          {confidentialReportsWording.text("createConfidentialReportDialog.careerAndEducationComeFrom")}
        </p>
        <FormError message={error ? messageFor(error) : null} />
      </div>
    </Modal>
  );
}

/** Every file of every CV, the primary CV's first and each newest first. */
function cvOptionsOf(documents: PersonDocument[]): CvOption[] {
  return documents
    .filter((document) => document.category === "cv" && document.versions.length > 0)
    .sort((a, b) => Number(b.primaryCv) - Number(a.primaryCv))
    .flatMap((document) =>
      document.versions.map((version, index) => ({
        versionId: version.id,
        label: [
          version.fileName,
          `v${version.versionNo}`,
          formatInstantDate(version.uploadedAt),
          document.primaryCv && index === 0 ? "primary CV" : null,
        ]
          .filter(Boolean)
          .join(" · "),
      })),
    );
}

function defaultCvOf(options: CvOption[], documents: PersonDocument[], preferred: string | null | undefined): string {
  if (preferred !== undefined) {
    return preferred && options.some((option) => option.versionId === preferred) ? preferred : NO_CV;
  }
  const primary = documents.find((document) => document.category === "cv" && document.primaryCv);
  return primary?.versions[0]?.id ?? options[0]?.versionId ?? NO_CV;
}
