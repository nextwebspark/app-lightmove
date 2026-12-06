import { useMutation, useQuery } from "@tanstack/react-query";
import { useState, type ReactNode } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { ActionMenu, MenuItem } from "../../../components/ui/ActionMenu";
import { Button, useToast } from "../../../components/ui";
import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { cn } from "../../../lib/cn";
import { dayKeyOf, daysBetween } from "../../../lib/datetime";
import { messageFor } from "../../../lib/errorCodes";
import { countOf, formatInstantDate, joinNames } from "../../../lib/format";
import { saveBlob } from "../../../lib/saveBlob";
import type { CandidateCompensation, PersonDocumentVersion } from "../../candidates/api/types";
import type { CandidateScorecard } from "../../candidates/api/scorecardTypes";
import { pdfFileNameOf } from "../../candidates/lib/documents";
import { usePersonDocuments } from "../../candidates/lib/usePersonDocuments";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import { downloadConfidentialReportPdf } from "../api/confidentialReportApi";
import { listReportTemplates, REPORT_TEMPLATES_KEY } from "../api/reportTemplatesApi";
import type { ConfidentialReport, ConfidentialReportFailure } from "../api/types";
import { stateOf, templateNameOf } from "../lib/reportDraft";
import { templateKeyOf, templateOptionsOf, type TemplateChoice } from "../lib/templatePicker";
import { isDrafting, useConfidentialReport, type ConfidentialReportActions } from "../lib/useConfidentialReport";
import { ConfidentialReportReview } from "./ConfidentialReportReview";
import { WaitingDot } from "./WaitingDot";
import { CreateConfidentialReportDialog } from "./CreateConfidentialReportDialog";
import { confidentialReportsWording } from "../wording";

const FAILURES: Record<ConfidentialReportFailure, string> = {
  cvUnreadable:
    "The CV couldn't be read — it may be a scanned image. Choose another CV, or create the draft from the record alone.",
  aiUnavailable: "The AI couldn't answer just now. Try again in a moment.",
  processingRestricted: "Processing of this person's data is restricted, so nothing was read or drafted.",
  stoppedUnexpectedly: "The draft stopped before it finished. Try again.",
};

/**
 * The Assessment tab's confidential report (`PositionExecutiveAssessment.dc.html`): the latest one for this person on
 * this position, from Create through drafting and review to the document it was filed as. Staff only.
 */
export function ConfidentialReportCard({
  projectId,
  candidateId,
  candidateName,
  positionTitle,
  compensation,
  scorecard,
  onOpenDocuments,
}: {
  projectId: string;
  candidateId: string;
  candidateName: string;
  positionTitle: string;
  compensation: CandidateCompensation | null;
  scorecard: CandidateScorecard | undefined;
  onOpenDocuments?: () => void;
}) {
  const actions = useConfidentialReport(projectId, candidateId);
  const toast = useToast();
  const vocabulary = useWorkspaceVocabulary();
  const [dialog, setDialog] = useState<"none" | "create" | "review" | "discard">("none");
  const [templateChoice, setTemplateChoice] = useState<TemplateChoice | undefined>(undefined);
  const report = actions.report.data;

  if (actions.report.isError && !report) {
    return (
      <Frame>
        <p className="text-meta text-u-text3">{messageFor(actions.report.error)}</p>
      </Frame>
    );
  }
  if (!report) return null;

  const openCreate = (choice?: TemplateChoice) => {
    actions.start.reset();
    setTemplateChoice(choice);
    setDialog("create");
  };

  return (
    <>
      <Frame>
        {report.status === "none" && (
          <Row
            glyph={<Glyph />}
            title="Confidential report"
            line={confidentialReportsWording.text("confidentialReportCard.theReportTheReadsOn", {
              contactLower: vocabulary.contactLower,
            })}
          >
            <Button size="xs" onClick={() => openCreate()}>
              Create confidential report
            </Button>
          </Row>
        )}
        {isDrafting(report.status) && (
          <div role="status" className="flex items-center gap-3">
            <span className="grid size-8 flex-none place-items-center">
              <span className="size-4 animate-spin rounded-full border-2 border-u-border-strong border-t-u-accent" />
            </span>
            <div className="min-w-0 flex-1">
              <div className="text-note font-semibold text-u-text">Creating the draft</div>
              <div className="mt-0.5 text-meta text-u-text3">
                {confidentialReportsWording.text("confidentialReportCard.readingTheCvTheRecord")}
              </div>
            </div>
          </div>
        )}
        {report.status === "review" && (
          <Row glyph={<Glyph />} title="Confidential report" line={reviewLineOf(report)} mono>
            <Button size="xs" onClick={() => setDialog("review")}>
              Review draft
            </Button>
            <ActionMenu label="More for this draft" triggerClassName="size-[30px] border-u-border-strong">
              {(close) =>
                report.documentId ? (
                  <MenuItem
                    icon={ICONS.fileText}
                    note={confidentialReportsWording.text("confidentialReportCard.theReportCreatedBeforeThis")}
                    disabled={!onOpenDocuments}
                    onSelect={() => {
                      close();
                      onOpenDocuments?.();
                    }}
                  >
                    Open in Documents
                  </MenuItem>
                ) : (
                  <MenuItem
                    icon={ICONS.trash}
                    tone="danger"
                    onSelect={() => {
                      close();
                      setDialog("discard");
                    }}
                  >
                    Discard draft
                  </MenuItem>
                )
              }
            </ActionMenu>
          </Row>
        )}
        {report.status === "created" && (
          <CreatedRow
            projectId={projectId}
            candidateId={candidateId}
            report={report}
            actions={actions}
            onEdit={() => setDialog("review")}
            onStartAgain={(choice) => openCreate(choice)}
            onOpenDocuments={onOpenDocuments}
          />
        )}
        {report.status === "failed" && (
          <div role="alert" className="flex flex-wrap items-center gap-x-3 gap-y-2.5">
            <span className="grid size-8 flex-none place-items-center rounded-u-control bg-u-offlimits-tint text-u-offlimits">
              <Icon d={ICONS.warning} size={15} />
            </span>
            <div className="min-w-44 flex-1">
              <div className="text-note font-semibold text-u-text">
                {confidentialReportsWording.text("confidentialReportCard.couldntCreateTheDraft")}
              </div>
              <div className="mt-0.5 text-meta text-u-text3">
                {report.failure ? FAILURES[report.failure] : FAILURES.stoppedUnexpectedly}
              </div>
            </div>
            <Button size="xs" variant="secondary" onClick={() => openCreate({ prefer: templateKeyOf(report) })}>
              Try again
            </Button>
          </div>
        )}
      </Frame>

      <CreateConfidentialReportDialog
        open={dialog === "create"}
        candidateName={candidateName}
        positionTitle={positionTitle}
        actions={actions}
        preferredCvVersionId={retryCvOf(report)}
        templateChoice={templateChoice}
        onClose={() => setDialog("none")}
      />
      {report.draft && (
        <ConfidentialReportReview
          open={dialog === "review"}
          report={report}
          candidateName={candidateName}
          positionTitle={positionTitle}
          compensation={compensation}
          scorecard={scorecard}
          actions={actions}
          onClose={() => setDialog("none")}
          onCreated={() => {
            setDialog("none");
            toast.success(confidentialReportsWording.text("confidentialReportCard.confidentialReportCreatedItIsToast"));
          }}
        />
      )}
      <ConfirmDialog
        open={dialog === "discard"}
        title="Discard this draft?"
        confirmLabel="Discard draft"
        pending={actions.discard.isPending}
        onConfirm={() =>
          actions.discard.mutate(undefined, {
            onSuccess: () => setDialog("none"),
            onError: (failure) => {
              setDialog("none");
              toast.error(messageFor(failure));
            },
          })
        }
        onClose={() => setDialog("none")}
      >{confidentialReportsWording.text("confidentialReportCard.theValuesAndYourChanges")}</ConfirmDialog>
    </>
  );
}

function CreatedRow({
  projectId,
  candidateId,
  report,
  actions,
  onEdit,
  onStartAgain,
  onOpenDocuments,
}: {
  projectId: string;
  candidateId: string;
  report: ConfidentialReport;
  actions: ConfidentialReportActions;
  onEdit: () => void;
  onStartAgain: (choice: TemplateChoice) => void;
  onOpenDocuments?: () => void;
}) {
  const toast = useToast();
  const current = templateKeyOf(report);
  const templates = useQuery({ queryKey: REPORT_TEMPLATES_KEY, queryFn: ({ signal }) => listReportTemplates(signal) });
  const hasAnother = templateOptionsOf(templates.data ?? []).some((option) => option.ready && option.key !== current);
  const templateName = templateNameOf(report) ?? "Deleted template";
  const { documents, download } = usePersonDocuments(actions.scope);
  const document = documents.data?.find((each) => each.id === report.documentId);
  const latest: PersonDocumentVersion | undefined = document?.versions[0];
  const carried = report.attachments.filter((attachment) => attachment.onFile).map((attachment) => attachment.fileName);
  const gone = report.attachments.filter((attachment) => !attachment.onFile).map((attachment) => attachment.fileName);
  const pdf = useMutation({
    mutationFn: () => downloadConfidentialReportPdf(projectId, candidateId),
    onSuccess: (blob) => latest && saveBlob(blob, pdfFileNameOf(latest.fileName)),
    onError: (failure) => toast.error(messageFor(failure)),
  });

  const meta = latest
    ? [templateName, `v${latest.versionNo}`, latest.uploadedByName, formatInstantDate(latest.uploadedAt)]
        .filter(Boolean)
        .join(" · ")
    : document === undefined && documents.isSuccess
      ? confidentialReportsWording.text("confidentialReportCard.removedFromDocumentsCreateIt")
      : templateName;

  return (
    <Row
      glyph={
        <span className="grid h-[38px] w-8 flex-none place-items-end justify-center rounded-sm border border-u-border bg-u-accent-tint pb-1 font-mono text-eyebrow font-bold uppercase tracking-tight text-u-accent">
          docx
        </span>
      }
      title="Confidential report"
      line={meta}
      mono
    >
      {document && latest?.pdfConvertible && (
        <Button
          size="xs"
          variant="secondary"
          title={carried.length > 0 ? `PDF, with ${joinNames(carried)} at the end` : "PDF of the report"}
          loading={pdf.isPending}
          onClick={() => pdf.mutate()}
        >
          <Icon d={ICONS.download} size={12} />
          PDF
        </Button>
      )}
      {document && latest && (
        <Button
          size="xs"
          variant="secondary"
          title="DOCX, the report alone — to edit in Word"
          onClick={() => void download(document, latest)}
        >
          <Icon d={ICONS.download} size={12} />
          DOCX
        </Button>
      )}
      <span className="relative flex-none">
        <ActionMenu
          label={gone.length > 0 ? "More for this report — an attached document was deleted" : "More for this report"}
          width={260}
          triggerClassName="size-[30px] border-u-border-strong"
        >
          {(close) => (
            <>
              <p className="border-b border-u-border px-2 pb-2 pt-1 text-meta text-u-text3">
                {menuHeadOf(carried, gone)}
              </p>
              <MenuItem
                icon={ICONS.pencil}
                note={
                  report.draft
                    ? confidentialReportsWording.text("confidentialReportCard.changeTheValuesAndCreate")
                    : confidentialReportsWording.text("confidentialReportCard.itsDraftHasExpiredStart")
                }
                disabled={!report.draft}
                onSelect={() => {
                  close();
                  onEdit();
                }}
              >
                Edit and re-create
              </MenuItem>
              <MenuItem
                icon={ICONS.file}
                note={
                  report.draft
                    ? confidentialReportsWording.text("confidentialReportCard.readTheSourcesAgainYour")
                    : confidentialReportsWording.text("confidentialReportCard.readTheSourcesAgainFor")
                }
                onSelect={() => {
                  close();
                  onStartAgain({ prefer: current });
                }}
              >
                Start a new draft
              </MenuItem>
              {templates.isSuccess && hasAnother && (
                <MenuItem
                  icon={ICONS.copy}
                  note={confidentialReportsWording.text("confidentialReportCard.aNewDraftForThe")}
                  onSelect={() => {
                    close();
                    onStartAgain({ avoid: current });
                  }}
                >
                  Create from another template
                </MenuItem>
              )}
              {onOpenDocuments && (
                <MenuItem
                  icon={ICONS.fileText}
                  onSelect={() => {
                    close();
                    onOpenDocuments();
                  }}
                >
                  Open in Documents
                </MenuItem>
              )}
            </>
          )}
        </ActionMenu>
        {gone.length > 0 && <WaitingDot />}
      </span>
    </Row>
  );
}

/** What the PDF carries, or which attachment was deleted since and is left out. */
function menuHeadOf(carried: readonly string[], gone: readonly string[]): string {
  if (gone.length > 0) {
    const one = gone.length === 1;
    return `${joinNames(gone)} ${one ? "was" : "were"} deleted. The PDF now leaves ${one ? "it" : "them"} out.`;
  }
  const carries = carried.length > 0 ? countOf(carried.length, "attachment") : "no attachments";
  return confidentialReportsWording.text("confidentialReportCard.thePdfCarriesTheDocx", { carries });
}

/** A retry offers the CV the failed draft read, except the one that could not be read; otherwise the primary CV. */
function retryCvOf(report: ConfidentialReport): string | null | undefined {
  if (report.status !== "failed") return undefined;
  return report.failure === "cvUnreadable" ? null : report.cvVersionId;
}

/** A draft is said to expire only in its last week, so the line stays short until then. */
const EXPIRY_NOTICE_DAYS = 7;

/** "Draft ready · 1 value to settle · 2 empty", or that nothing waits; and when it expires, in its last week. */
function reviewLineOf(report: ConfidentialReport): string {
  const fields = report.draft?.fields ?? [];
  const unsettled = fields.filter((field) => stateOf(field, undefined) === "unsettled").length;
  const empty = fields.filter((field) => stateOf(field, undefined) === "empty").length;
  const waits = [unsettled ? `${countOf(unsettled, "value")} to settle` : null, empty ? `${empty} empty` : null].filter(
    Boolean,
  );
  const expiresSoon =
    report.expiresAt !== null &&
    daysBetween(dayKeyOf(new Date()), dayKeyOf(new Date(report.expiresAt))) <= EXPIRY_NOTICE_DAYS;
  const expiry = expiresSoon ? ` · expires ${formatInstantDate(report.expiresAt)}` : "";
  return `Draft ready · ${waits.join(" · ") || "nothing waits on you"}${expiry}`;
}

function Frame({ children }: { children: ReactNode }) {
  return (
    <div
      data-screen-label="Confidential report"
      className="relative mt-3 rounded-lg border border-u-border-strong bg-u-surface px-3.5 py-3"
    >
      {children}
    </div>
  );
}

function Glyph() {
  return (
    <span className="grid size-8 flex-none place-items-center rounded-u-control bg-u-inferred-tint text-u-inferred">
      <Icon d={ICONS.fileText} size={15} />
    </span>
  );
}

function Row({
  glyph,
  title,
  line,
  mono = false,
  children,
}: {
  glyph: ReactNode;
  title: string;
  line: string;
  mono?: boolean;
  children: ReactNode;
}) {
  return (
    <div className="flex flex-wrap items-center gap-x-3 gap-y-2.5">
      {glyph}
      <div className="min-w-44 flex-1">
        <div className="text-note font-semibold text-u-text">{title}</div>
        <div className={cn("mt-0.5 text-meta text-u-text3", mono && "font-mono")}>{line}</div>
      </div>
      <div className="flex flex-none items-center gap-1.5">{children}</div>
    </div>
  );
}
