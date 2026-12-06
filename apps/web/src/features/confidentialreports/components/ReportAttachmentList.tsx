import { useMutation } from "@tanstack/react-query";
import { useRef, useState, type KeyboardEvent } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { LinesSkeleton } from "../../../components/ui";
import { CheckBox } from "../../../components/ui/FilterCheckRow";
import { ApiRequestError } from "../../../lib/apiClient";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import { uploadDocument, type DocumentScope } from "../../candidates/api/documentsApi";
import { categoryOf, DOCUMENT_ACCEPT, guessCategory } from "../../candidates/lib/documents";
import { usePersonDocuments } from "../../candidates/lib/usePersonDocuments";
import { attachLineOf, attachmentRowsOf, howAttachedOf, MOST_ATTACHMENTS, moved } from "../lib/reportAttachments";
import { confidentialReportsWording } from "../wording";

/**
 * Attach at the end (`PositionConfidentialReport.dc.html`): the person's documents the PDF carries after the report,
 * ticked in the order they follow it. A ticked one is dragged, or moved with the arrow keys on its handle; a document
 * uploaded here is ticked at once, and one already on file with the same bytes is ticked instead.
 */
export function ReportAttachmentList({
  scope,
  ticked,
  refusedDocumentId,
  onChange,
}: {
  scope: DocumentScope;
  ticked: readonly string[];
  /** The one Create refused, marked until it is unticked. */
  refusedDocumentId: string | null;
  onChange: (ticked: string[]) => void;
}) {
  const { documents, refresh } = usePersonDocuments(scope);
  const fileInput = useRef<HTMLInputElement>(null);
  const [dragged, setDragged] = useState<number | null>(null);

  const rows = attachmentRowsOf(documents.data ?? [], ticked);
  const shown = rows.filter((row) => row.ticked).map((row) => row.document.id);
  /** Ticked but not in the list yet: an upload whose refetch has not landed keeps its place. */
  const pending = ticked.filter((id) => !shown.includes(id));
  const full = shown.length >= MOST_ATTACHMENTS;

  const tick = (id: string) => {
    if (!ticked.includes(id) && !full) onChange([...ticked, id]);
  };
  const toggle = (id: string) => (ticked.includes(id) ? onChange(ticked.filter((each) => each !== id)) : tick(id));
  const move = (from: number, to: number) => onChange([...moved(shown, from, to), ...pending]);

  const upload = useMutation({
    mutationFn: (file: File) =>
      uploadDocument(scope, file, { category: guessCategory(file.name), asNewDocument: false }),
    onSuccess: (uploaded) => {
      refresh();
      tick(uploaded.document.id);
    },
    onError: (failure) => {
      const sameBytes = failure instanceof ApiRequestError ? failure.problem.duplicateOf?.documentId : undefined;
      if (sameBytes) {
        upload.reset();
        tick(sameBytes);
      }
    },
  });

  const handleKeys = (event: KeyboardEvent<HTMLButtonElement>, index: number) => {
    if (event.key !== "ArrowUp" && event.key !== "ArrowDown") return;
    event.preventDefault();
    move(index, event.key === "ArrowUp" ? index - 1 : index + 1);
  };

  return (
    <>
      <p className="mt-2 text-meta text-u-text3">
        {confidentialReportsWording.text("reportAttachmentList.addedUntouchedAtTheEnd")}
      </p>
      {documents.isPending ? (
        <div className="mt-2.5">
          <LinesSkeleton />
        </div>
      ) : documents.isError ? (
        <p className="mt-2.5 text-meta text-u-text3">{messageFor(documents.error)}</p>
      ) : rows.length === 0 ? (
        <p className="mt-2.5 text-meta text-u-text3">
          {confidentialReportsWording.text("reportAttachmentList.noDocumentOnFileCan")}
        </p>
      ) : (
        <ul
          aria-label="Documents to attach"
          className="mt-2.5 overflow-hidden rounded-lg border border-u-border"
          onDragOver={(event) => event.preventDefault()}
        >
          {rows.map(({ document, ticked: on }, index) => {
            const file = document.versions[0].fileName;
            const category = categoryOf(document.category);
            const refused = on && document.id === refusedDocumentId;
            return (
              <li
                key={document.id}
                draggable={on}
                onDragStart={() => setDragged(index)}
                onDragEnd={() => setDragged(null)}
                onDrop={() => {
                  if (dragged !== null && on) move(dragged, index);
                  setDragged(null);
                }}
                className={cn(
                  "flex items-center gap-2.5 border-b border-u-border px-3 py-2 last:border-b-0",
                  refused && "bg-u-offlimits-tint",
                  dragged === index && "opacity-60",
                )}
              >
                {on ? (
                  <button
                    type="button"
                    aria-label={`Move ${file}`}
                    title="Drag to reorder, or use the arrow keys"
                    onKeyDown={(event) => handleKeys(event, index)}
                    className="w-3.5 flex-none cursor-grab font-mono text-meta font-bold tracking-tighter text-u-text3"
                  >
                    ⋮⋮
                  </button>
                ) : (
                  <span aria-hidden="true" className="w-3.5 flex-none" />
                )}
                <button
                  type="button"
                  role="checkbox"
                  aria-checked={on}
                  aria-label={`Attach ${file}`}
                  disabled={!on && full}
                  onClick={() => toggle(document.id)}
                  className="flex-none disabled:opacity-40"
                >
                  <CheckBox checked={on} />
                </button>
                <span className="min-w-0 flex-1">
                  <span className="flex flex-wrap items-center gap-1.5">
                    <span className="min-w-0 truncate text-note font-semibold text-u-text">{file}</span>
                    <span className={cn("rounded-sm px-1.5 py-px type-tag", category.className)}>{category.label}</span>
                  </span>
                  <span className="mt-0.5 block font-mono text-meta text-u-text3">
                    {refused
                      ? confidentialReportsWording.text("reportAttachmentList.cantBeAddedToThe")
                      : howAttachedOf(document)}
                  </span>
                </span>
              </li>
            );
          })}
        </ul>
      )}
      <div className="mt-2 flex flex-wrap items-center justify-between gap-2">
        <span className="font-mono text-meta text-u-text3">
          {full ? confidentialReportsWording.text("reportAttachmentList.atMostDocumentsUntickOne", {
            mostAttachments: MOST_ATTACHMENTS,
          }) : attachLineOf(shown.length)}
        </span>
        <button
          type="button"
          disabled={upload.isPending || full}
          onClick={() => fileInput.current?.click()}
          className="inline-flex items-center gap-1.5 text-note font-semibold text-u-accent hover:underline disabled:opacity-50"
        >
          <Icon d={ICONS.uploadCloud} size={12} />
          {upload.isPending ? "Uploading…" : "Upload a document"}
        </button>
        <input
          ref={fileInput}
          type="file"
          hidden
          aria-label="Document to attach"
          accept={DOCUMENT_ACCEPT}
          onChange={(event) => {
            const file = event.target.files?.[0];
            if (file) upload.mutate(file);
            event.target.value = "";
          }}
        />
      </div>
      {upload.isError && (
        <p role="alert" className="mt-1.5 text-meta text-u-offlimits">
          {messageFor(upload.error)}
        </p>
      )}
    </>
  );
}
