import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, FormError, Modal, Select } from "../../../components/ui";
import { formatInstantDate } from "../../../lib/format";
import { messageFor } from "../../../lib/errorCodes";
import { DOCUMENTS_KEY, listDocuments, uploadDocument } from "../../candidates/api/documentsApi";
import type { PersonDocument } from "../../candidates/api/types";
import type { ConfidentialReportActions } from "../lib/useConfidentialReport";

const NO_CV = "";

interface CvOption {
  versionId: string;
  label: string;
}

/**
 * Create confidential report (`PositionConfidentialReport.dc.html`, the create dialog): the template, and the CV the
 * draft reads — the primary CV's latest file unless another is chosen, or none, when the record fills the career.
 */
export function CreateConfidentialReportDialog({
  open,
  candidateName,
  positionTitle,
  actions,
  preferredCvVersionId,
  onClose,
}: {
  open: boolean;
  candidateName: string;
  positionTitle: string;
  actions: ConfidentialReportActions;
  /** The CV the last draft read, offered again on a retry; undefined picks the primary CV. */
  preferredCvVersionId?: string | null;
  onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const documents = useQuery({
    queryKey: DOCUMENTS_KEY(actions.scope),
    queryFn: ({ signal }) => listDocuments(actions.scope, signal),
    enabled: open,
  });
  const options = cvOptionsOf(documents.data ?? []);
  const [chosen, setChosen] = useState<string | null>(null);
  const cvVersionId = chosen ?? defaultCvOf(options, documents.data ?? [], preferredCvVersionId);
  const fileInput = useRef<HTMLInputElement>(null);

  const upload = useMutation({
    mutationFn: (file: File) => uploadDocument(actions.scope, file, { category: "cv", asNewDocument: false }),
    onSuccess: (uploaded) => {
      setChosen(uploaded.document.versions[0]?.id ?? null);
      void queryClient.invalidateQueries({ queryKey: DOCUMENTS_KEY(actions.scope) });
    },
  });

  const handleStart = () =>
    actions.start.mutate(
      { template: "standard", cvVersionId: cvVersionId || null },
      {
        onSuccess: () => {
          upload.reset();
          setChosen(null);
          onClose();
        },
      },
    );

  const handleClose = () => {
    actions.start.reset();
    upload.reset();
    setChosen(null);
    onClose();
  };

  const error = documents.error ?? actions.start.error ?? upload.error;

  return (
    <Modal
      open={open}
      onClose={handleClose}
      title="Create confidential report"
      subtitle={`For ${candidateName} on ${positionTitle}. You check every value before it is created.`}
      className="md:w-[500px]"
      footer={
        <div className="flex w-full flex-wrap items-center justify-end gap-2">
          <span className="me-auto font-mono text-meta text-u-text3">Seen by your team only</span>
          <Button variant="secondary" onClick={handleClose}>
            Cancel
          </Button>
          <Button onClick={handleStart} loading={actions.start.isPending} disabled={!documents.isSuccess}>
            Start draft
          </Button>
        </div>
      }
    >
      <div className="pb-1">
        <span id="cr-template-label" className="mb-1.5 block font-mono type-micro-label text-u-text3">
          Template
        </span>
        <div role="radiogroup" aria-labelledby="cr-template-label" className="grid gap-1.5">
          <button
            type="button"
            role="radio"
            aria-checked="true"
            className="flex w-full items-start gap-2.5 rounded-lg border border-u-accent bg-u-accent-tint px-3 py-2.5 text-start"
          >
            <span
              aria-hidden="true"
              className="mt-0.5 size-3.5 flex-none rounded-full border-4 border-u-accent-solid bg-u-surface"
            />
            <span className="min-w-0 flex-1">
              <span className="flex items-center gap-1.5 text-note font-semibold text-u-text">
                Standard
                <span className="rounded-sm bg-u-raised px-1.5 py-px font-mono text-eyebrow font-bold uppercase tracking-wide text-u-text3">
                  Default
                </span>
              </span>
              <span className="mt-0.5 block font-mono text-meta text-u-text3">
                Built in · branded with your workspace
              </span>
            </span>
          </button>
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
                No CV on file. Career and education will come from the record, which can be out of date.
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
                accept=".pdf,.doc,.docx,.odt,.rtf,.txt"
                onChange={(event) => {
                  const file = event.target.files?.[0];
                  if (file) upload.mutate(file);
                  event.target.value = "";
                }}
              />
            </div>
          )
        )}

        <p className="mt-3.5 text-meta text-u-text3">
          Career and education come from the CV first. Package, notice, mobility and motivation come from the record,
          then this assessment, then your calls and notes. Where they disagree, you choose.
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
