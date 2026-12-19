import { keepPreviousData, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { LinesSkeleton, useToast } from "../../../components/ui";
import { messageFor } from "../../../lib/errorCodes";
import { useAddressedPanel } from "../../../lib/useAddressedPanel";
import { CandidateDrawerById } from "../../candidates/components/CandidateDrawerById";
import { markKindOf } from "../../candidates/lib/consentChoice";
import { drawerSectionOf, OPEN_RECORD_COMPANIONS, POSITION_STAFF_TABS, type DrawerSection } from "../../candidates/lib/drawerTabs";
import { EmailComposerDialog } from "../../outreach/components/EmailComposerDialog";
import { NoteComposerModal } from "../../outreach/components/NoteComposerModal";
import { mailboxStateOf, type MailboxState } from "../../outreach/lib/mailboxState";
import { useMailbox } from "../../outreach/lib/useMailbox";
import type { Project } from "../../projects/api/types";
import { isArchived } from "../../projects/lib/filtering";
import { NextActionModal, type NextActionTarget } from "../../tasks/components/NextActionModal";
import { usePipelineCatalog } from "../../workspace/lib/usePipelineCatalog";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import * as pipelineApi from "../api/pipelineApi";
import type { PipelineRow } from "../api/types";
import { cardConsentLinesOf, declinedHiddenTitleOf } from "../lib/positionConsent";
import { useCardConsents } from "../lib/useCardConsents";
import { useBoardMove, useClientVisibility } from "../lib/usePipelineWrites";
import { ConsentPromptDialog } from "./ConsentPromptDialog";
import { PipelineBoard } from "./PipelineBoard";
import type { CardConsent } from "./PipelineCard";
import type { CardActionKind, CardActionsUnavailable } from "./PipelineCardActions";
import { PositionConsentPopup } from "../../candidates/components/consent/PositionConsentPopup";
import { ScheduleCallLauncher } from "./ScheduleCallLauncher";
import { pipelineWording } from "../wording";
import { CaptureExtensionHint } from "../../extension/components/CaptureExtensionHint";

/**
 * In universe read as the position's pipeline (`Position.dc.html`, `view=pipeline`): every executive on the position
 * as a board, narrowed by the toolbar's search, which the server matches as it does the grid's. `?candidate=` opens that executive's drawer —
 * where a notification, an email and My tasks send someone. A card's Log call, Email, Add note and Schedule open
 * their dialogs here, one at a time. Staff-only: the read is the position's WORK_EXECUTE.
 */
export function PipelineView({
  project,
  search,
  selectedIds,
  onToggleSelected,
  onExpand,
}: {
  project: Project;
  /** Already debounced. */
  search: string;
  selectedIds: ReadonlySet<string>;
  onToggleSelected: (candidateId: string) => void;
  /** The open executive's Open full page, into the Executives view. */
  onExpand?: (candidateId: string) => void;
}) {
  const queryClient = useQueryClient();
  const { catalog } = usePipelineCatalog();
  const [searchParams] = useSearchParams();
  const openPanel = useAddressedPanel("candidate", OPEN_RECORD_COMPANIONS);
  const [nextActionFor, setNextActionFor] = useState<NextActionTarget | null>(null);
  const [cardAction, setCardAction] = useState<{ kind: CardActionKind; row: PipelineRow } | null>(null);
  const [consentFor, setConsentFor] = useState<PipelineRow | null>(null);
  const [consentPrompt, setConsentPrompt] = useState<PipelineRow | null>(null);
  const consents = useCardConsents(project.id);
  const vocabulary = useWorkspaceVocabulary();
  const toast = useToast();
  const mailbox = useMailbox();

  const openCandidateId = openPanel.value;
  const focusNoteId = searchParams.get("note");
  const focusSection = drawerSectionOf(searchParams.get("section"));
  const requestedTab = searchParams.get("tab");
  const focusTab = POSITION_STAFF_TABS.find((tab) => tab === requestedTab) ?? null;
  const openCandidate = (candidateId: string, section: DrawerSection | null = null) =>
    openPanel.open(candidateId, section ? { section } : undefined);

  const query = { q: search, pipelineStage: "" };
  const queryKey = pipelineApi.PIPELINE_KEY(project.id, query);
  const pipeline = useQuery({
    queryKey,
    queryFn: ({ signal }) => pipelineApi.getPipeline(project.id, query, signal),
    placeholderData: keepPreviousData,
  });

  const visibility = useClientVisibility(project.id);
  const boardMove = useBoardMove(project.id, queryKey);

  const rows = pipeline.data?.rows ?? [];
  const stageCounts = pipeline.data?.stageCounts ?? [];

  const actionsUnavailable = cardActionsUnavailableOf(mailboxStateOf(mailbox), isArchived(project));
  const refreshPipeline = () =>
    void queryClient.invalidateQueries({ queryKey: pipelineApi.PIPELINE_KEY_PREFIX(project.id) });
  const closeCardAction = () => {
    setCardAction(null);
    refreshPipeline();
  };
  const openContact = (row: PipelineRow) => openCandidate(row.candidateId, "contact");
  const showToClient = (row: PipelineRow, clientVisible: boolean) =>
    visibility.mutate({ candidateId: row.candidateId, clientVisible });
  const consentKindOf = (row: PipelineRow) => markKindOf(consents.rowOf(row.candidateId)?.standing);
  // A firm that tracks consent is warned before showing someone with no yes on record; it is never refused.
  const toggleVisible = (row: PipelineRow) => {
    if (row.clientHiddenReason || consentKindOf(row) === "declined") return;
    if (!row.clientVisible && consents.asksBeforeShowing && consentKindOf(row) === "none") setConsentPrompt(row);
    else showToClient(row, !row.clientVisible);
  };
  const consentOf = consents.on
    ? (row: PipelineRow): CardConsent => {
        const consentRow = consents.rowOf(row.candidateId);
        const lines = cardConsentLinesOf(consentRow, project.positionTitle);
        return {
          lines,
          declinedWhy: lines.kind === "declined" ? declinedHiddenTitleOf(consentRow) : null,
          onOpen: () => setConsentFor(row),
        };
      }
    : undefined;

  const openNextAction = (row: PipelineRow) =>
    setNextActionFor({
      projectId: project.id,
      candidateId: row.candidateId,
      personId: row.personId,
      executiveName: row.fullName,
      taskId: row.nextAction?.taskId ?? null,
    });

  return (
    <>
      {pipeline.isError ? (
        <p role="alert" className="px-5 py-6 text-note text-u-text3">
          {messageFor(pipeline.error)}
        </p>
      ) : pipeline.isPending ? (
        <div className="px-5 py-4">
          <LinesSkeleton lines={6} />
        </div>
      ) : (
        <>
          {rows.length === 0 && (
            <p role="status" className="px-5 pt-3 text-note text-u-text3">
              {search.trim()
                ? pipelineWording.text("pipelineView.noExecutivesMatchThatSearch")
                : pipelineWording.text("pipelineView.noExecutivesOnThisPosition")}
            </p>
          )}
          {rows.length === 0 && !search.trim() && <CaptureExtensionHint className="px-5 pt-1.5 text-note text-u-text3" />}
          <PipelineBoard
            projectId={project.id}
            clientName={project.clientName}
            rows={rows}
            stageCounts={stageCounts}
            catalog={catalog}
            selectedIds={selectedIds}
            onToggleSelected={onToggleSelected}
            actionsUnavailable={actionsUnavailable}
            onOpen={(candidateId) => openCandidate(candidateId)}
            onMove={(placement) => boardMove.mutate(placement)}
            onToggleVisible={toggleVisible}
            onOpenNextAction={openNextAction}
            onAction={(kind, row) => setCardAction({ kind, row })}
            consentOf={consentOf}
          />
        </>
      )}

      <NextActionModal target={nextActionFor} onClose={() => setNextActionFor(null)} />

      {consentPrompt && (
        <ConsentPromptDialog
          projectId={project.id}
          personId={consentPrompt.personId}
          fullName={consentPrompt.fullName}
          asked={consents.rowOf(consentPrompt.candidateId)?.standing === "asked"}
          onClose={() => setConsentPrompt(null)}
          onShowAnyway={() => {
            visibility.mutate(
              { candidateId: consentPrompt.candidateId, clientVisible: true },
              {
                onSuccess: () =>
                  toast.success(
                    pipelineWording.text("pipelineView.visibleToTheWithoutConsentToast", {
                      unitLower: vocabulary.unitLower,
                    }),
                  ),
              },
            );
            setConsentPrompt(null);
          }}
          onRecordConsent={() => {
            setConsentFor(consentPrompt);
            setConsentPrompt(null);
          }}
        />
      )}
      {consentFor && consents.on && (
        <PositionConsentPopup
          position={{ projectId: project.id, title: project.positionTitle, context: project.clientName }}
          personId={consentFor.personId}
          onSaved={refreshPipeline}
          onClose={() => setConsentFor(null)}
        />
      )}

      <NoteComposerModal
        projectId={project.id}
        candidateId={cardAction?.row.candidateId ?? ""}
        fullName={cardAction?.row.fullName ?? ""}
        kind={cardAction?.kind === "call" ? "call" : cardAction?.kind === "note" ? "general" : null}
        onClose={() => setCardAction(null)}
        onSaved={refreshPipeline}
      />
      {cardAction?.kind === "email" && (
        <EmailComposerDialog
          projectId={project.id}
          candidateId={cardAction.row.candidateId}
          fullName={cardAction.row.fullName}
          onClose={closeCardAction}
        />
      )}
      {cardAction?.kind === "schedule" && (
        <ScheduleCallLauncher
          projectId={project.id}
          row={cardAction.row}
          onClose={closeCardAction}
          onOpenContact={openContact}
        />
      )}

      <CandidateDrawerById
        project={project}
        candidateId={openCandidateId}
        focusNoteId={focusNoteId}
        focusSection={focusSection}
        focusTab={focusTab}
        onClose={openPanel.close}
        onChanged={refreshPipeline}
        onExpand={onExpand}
      />
    </>
  );
}

/** Why a card's Email or Schedule cannot be pressed now, in the words the composer itself would use. */
function cardActionsUnavailableOf(mailbox: MailboxState, archived: boolean): CardActionsUnavailable {
  if (archived) return { email: "This position is archived", schedule: "This position is archived" };
  if (mailbox.kind === "unavailable") {
    const off = "Outreach email isn't switched on for your workspace";
    return { email: off, schedule: off };
  }
  const schedule =
    mailbox.kind === "loading"
      ? "Checking your mailbox…"
      : mailbox.kind === "refused"
        ? "Your mailbox couldn't be read just now"
        : mailbox.kind === "none"
          ? "Connect your mailbox to book a call"
          : mailbox.kind === "error"
            ? "Your mailbox needs reconnecting before a call can be booked"
            : null;
  return { email: null, schedule };
}
