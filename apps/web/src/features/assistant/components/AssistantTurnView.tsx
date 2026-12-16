import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useToast } from "../../../components/ui/Toast";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import { useProjectRowsChanged } from "../../../lib/projectRows";
import type { TriageCompanyStatus } from "../../triage/api/types";
import * as assistantApi from "../api/assistantApi";
import type { AssistantTurn, ChangesOutcome, ConfirmedChange, ProposalOutcome } from "../api/types";
import { AssistantAnswer } from "./AssistantAnswer";
import { AssistantChangesCard } from "./AssistantChangesCard";
import { AssistantHandoffCard } from "./AssistantHandoffCard";
import { AssistantProposalCard, outcomeLine } from "./AssistantProposalCard";
import { AssistantQuestionCard } from "./AssistantQuestionCard";
import { AssistantSteps } from "./AssistantSteps";
import { assistantWording } from "../wording";

/**
 * One question and its answer, with the card it proposed or the questions it asked. Filing the card happens
 * here; answering the questions is the panel's next ask, offered only while this is the chat's last turn.
 */
export function AssistantTurnView({
  turn,
  projectId,
  answerable = false,
  onAnswer,
}: {
  turn: AssistantTurn;
  projectId: string;
  answerable?: boolean;
  onAnswer?: (answers: string) => void;
}) {
  const queryClient = useQueryClient();
  const rowsChanged = useProjectRowsChanged();
  const toast = useToast();

  const filing = useMutation({
    mutationFn: ({ ids, status }: { ids: string[]; status: TriageCompanyStatus }) =>
      assistantApi.acceptProposal(turn.id, ids, status),
    onSuccess: async (result, { status }) => {
      await rowsChanged(projectId);
      void queryClient.invalidateQueries({ queryKey: assistantApi.ASSISTANT_THREAD_KEY(turn.threadId) });
      toast(outcomeLine({ status, added: result.added, skipped: result.skipped }));
    },
  });

  const confirming = useMutation({
    mutationFn: (changes: ConfirmedChange[]) => assistantApi.confirmChanges(turn.id, changes),
    onSuccess: async (result) => {
      await rowsChanged(projectId);
      void queryClient.invalidateQueries({ queryKey: assistantApi.ASSISTANT_THREAD_KEY(turn.threadId) });
      const made = result.results.filter((one) => one.applied).length;
      toast(made === 0 ? assistantWording.text("assistantTurnView.noChangeCouldBeMadeToast") : made === 1
        ? assistantWording.text("assistantTurnView.changeMadeToast", { made })
        : assistantWording.text("assistantTurnView.changesMadeToast", { made }));
    },
    // Confirmed already, from another tab: the stored outcome is the answer, so read it rather than show an error.
    onError: (error) => {
      if (codeOf(error) === "ASSISTANT_CHANGES_ALREADY_CONFIRMED") {
        void queryClient.invalidateQueries({ queryKey: assistantApi.ASSISTANT_THREAD_KEY(turn.threadId) });
      }
    },
  });
  // As with the proposal: the stored outcome wins, and until the thread refetches this panel's own answer stands in.
  const changesOutcome: ChangesOutcome | null = turn.changesApplied ?? confirming.data ?? null;

  // The stored outcome wins; until the thread refetches, this panel's own accept stands in for it.
  const outcome: ProposalOutcome | null =
    turn.proposalAccepted ??
    (filing.data && filing.variables
      ? { status: filing.variables.status, added: filing.data.added, skipped: filing.data.skipped }
      : null);

  return (
    <div>
      <QuestionBubble question={turn.question} />
      <AssistantSteps steps={turn.steps} />

      {turn.answer && <AssistantAnswer text={turn.answer} />}

      {turn.questions && turn.questions.length > 0 && (
        <div className="mt-3">
          <AssistantQuestionCard
            questions={turn.questions}
            answerable={answerable && Boolean(onAnswer)}
            onAnswer={(answers) => onAnswer?.(answers)}
          />
        </div>
      )}

      {turn.proposal && (
        <div className="mt-3">
          <AssistantProposalCard
            proposal={turn.proposal}
            outcome={outcome}
            filing={filing.isPending}
            onAccept={(ids, status) => filing.mutate({ ids, status })}
          />
        </div>
      )}

      {turn.proposedChanges && turn.proposedChanges.length > 0 && (
        <div className="mt-3">
          <AssistantChangesCard
            changes={turn.proposedChanges}
            outcome={changesOutcome}
            confirming={confirming.isPending}
            onConfirm={(changes) => confirming.mutate(changes)}
          />
        </div>
      )}

      {turn.handoffs?.map((handoff) => (
        <div key={handoff.url} className="mt-3">
          <AssistantHandoffCard handoff={handoff} />
        </div>
      ))}

      {confirming.isError && codeOf(confirming.error) !== "ASSISTANT_CHANGES_ALREADY_CONFIRMED" && (
        <p role="alert" className="mt-2 font-sans text-meta text-u-offlimits">
          {messageFor(confirming.error)}
        </p>
      )}

      {filing.isError && (
        <p role="alert" className="mt-2 font-sans text-[11.5px] text-u-offlimits">
          {messageFor(filing.error)}
        </p>
      )}
    </div>
  );
}

export function QuestionBubble({ question }: { question: string }) {
  return (
    <div className="mb-3.5 flex justify-end">
      <div className="max-w-[86%] rounded-[12px_12px_3px_12px] bg-u-raised px-3 py-2 font-sans text-[13px] leading-[1.5] text-u-text">
        {question}
      </div>
    </div>
  );
}
