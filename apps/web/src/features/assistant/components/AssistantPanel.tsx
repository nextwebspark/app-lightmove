import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { cn } from "../../../lib/cn";
import { ApiRequestError } from "../../../lib/apiClient";
import { messageFor } from "../../../lib/errorCodes";
import { focusFieldWithin } from "../../../lib/focusFieldWithin";
import { useEscapeKey } from "../../../lib/useEscapeKey";
import * as assistantApi from "../api/assistantApi";
import { useAssistant } from "../AssistantProvider";
import type { AssistantProposal, AssistantThread, LiveStep } from "../api/types";
import { type AwaitedAnswer, findLateAnswer, LATE_ANSWER_GIVE_UP_MS, LATE_ANSWER_POLL_MS } from "../lib/lateAnswer";
import { AssistantStarters } from "./AssistantStarters";
import { AssistantSteps } from "./AssistantSteps";
import { AssistantTurnView, QuestionBubble } from "./AssistantTurnView";
import { LinesSkeleton } from "../../../components/ui";
import { assistantWording } from "../wording";

const READING_STEP: LiveStep = { index: 0, label: "Reading your question", detail: null, done: false };

/** Once every tool has finished, the model still writes the answer — a gap that would read as a hang. */
function withWritingStep(steps: LiveStep[]): LiveStep[] {
  if (steps.length === 0) return [READING_STEP];
  if (steps.some((step) => !step.done)) return steps;
  return [...steps, { index: steps.length, label: "Writing the answer", detail: null, done: false }];
}

const NEVER_ANSWERED = new ApiRequestError({
  code: "ASSISTANT_UNAVAILABLE", detail: "The assistant could not answer", status: 503, correlationId: "none",
});

/**
 * Stands in for the suggested companies until the turn is saved: a list drawn early is redrawn under
 * the answer once it lands, which read as a glitch.
 */
function PreparingCard({ count }: { count: number }) {
  return (
    <div className="mt-3 flex items-center gap-2 rounded-[9px] border border-u-border bg-u-raised px-3 py-2.5">
      <Icon d="M21 12a9 9 0 1 1-6.2-8.6" size={11} className="flex-none animate-spin text-u-inferred" />
      <span className="font-sans text-[11.5px] text-u-text2">
        Preparing {count} suggested {count === 1 ? "company" : "companies"}…
      </span>
    </div>
  );
}

/**
 * The assistant, docked beside the page rather than over it: `role="complementary"` with no scrim,
 * so the grid next to it stays usable while it is open.
 *
 * <p>One chat at a time. Asking streams the steps as they happen; the card is drawn only with the
 * saved turn, once the answer is written.
 */
export function AssistantPanel({ contextLabel, projectId }: { contextLabel: string; projectId: string }) {
  const { isOpenFor, toggledByUser, closeAssistant, threadIdFor, showThread } = useAssistant();
  const open = isOpenFor(projectId);
  const threadId = threadIdFor(projectId);
  const [draft, setDraft] = useState("");
  const [historyOpen, setHistoryOpen] = useState(false);
  const composer = useRef<HTMLTextAreaElement>(null);
  const queryClient = useQueryClient();

  const thread = useQuery({
    queryKey: assistantApi.ASSISTANT_THREAD_KEY(threadId ?? ""),
    queryFn: () => assistantApi.getThread(threadId!),
    enabled: Boolean(threadId),
  });
  const turns = thread.data?.turns ?? [];

  const history = useQuery({
    queryKey: assistantApi.ASSISTANT_THREADS_KEY(projectId),
    queryFn: () => assistantApi.listThreads(projectId),
    enabled: historyOpen,
  });

  const [liveSteps, setLiveSteps] = useState<LiveStep[]>([]);
  const [liveProposal, setLiveProposal] = useState<AssistantProposal | null>(null);
  const [pendingQuestion, setPendingQuestion] = useState<string | null>(null);
  const [awaited, setAwaited] = useState<AwaitedAnswer | null>(null);
  const [neverAnswered, setNeverAnswered] = useState(false);
  const scroller = useRef<HTMLDivElement>(null);
  // Set when the person opens another chat mid-answer: the answer still lands in its own chat, but
  // must not pull them back to it.
  const movedOn = useRef(false);

  const asking = useMutation({
    mutationFn: (question: string) => {
      movedOn.current = false;
      setNeverAnswered(false);
      setLiveSteps([]);
      setLiveProposal(null);
      setPendingQuestion(question);
      return assistantApi.ask(
        projectId,
        question,
        threadId,
        (step) =>
          setLiveSteps((current) => [...current.filter((held) => held.index !== step.index), step]
            .sort((left, right) => left.index - right.index)),
        setLiveProposal,
      );
    },
    // The pending bubble and the saved turn swap in one synchronous block, so React draws them in one
    // frame: the question is never shown twice and the layout does not jump. The turn is appended to
    // the cached chat rather than the chat refetched, and a new chat is its one turn, read back behind
    // it for the title the server gave it; only an earlier chat never loaded here is read whole.
    onSuccess: async (turn) => {
      const key = assistantApi.ASSISTANT_THREAD_KEY(turn.threadId);
      const cached = queryClient.getQueryData<AssistantThread>(key);
      void queryClient.invalidateQueries({ queryKey: assistantApi.ASSISTANT_THREADS_KEY(projectId) });
      if (movedOn.current) {
        if (cached) queryClient.setQueryData(key, { ...cached, turns: [...cached.turns, turn] });
        return;
      }
      const fresh: AssistantThread = cached
        ? { ...cached, turns: [...cached.turns.filter((held) => held.id !== turn.id), turn] }
        : threadId === null
          ? { id: turn.threadId, title: turn.question, projectId, turns: [turn] }
          : await assistantApi.getThread(turn.threadId);
      setPendingQuestion(null);
      setLiveProposal(null);
      queryClient.setQueryData(key, fresh);
      if (!cached && threadId === null) void queryClient.invalidateQueries({ queryKey: key });
      showThread(projectId, turn.threadId);
    },
    // A slow answer is still saved, so it is looked for until it lands rather than asked for again. Any
    // other failure saved nothing, so the question goes back in the composer — the one way to resend
    // it, editable first — unless the person has already started typing something else.
    onError: (error, question) => {
      setPendingQuestion(null);
      setLiveProposal(null);
      if (!(error instanceof assistantApi.AnswerStillComing)) {
        setDraft((current) => current || question);
        return;
      }
      if (error.threadId) {
        setAwaited({ question, threadId: error.threadId, askedIn: threadId, turnsBefore: turns.length });
      }
    },
  });
  const resetAsking = asking.reset;
  // What the person is looking at when a late answer lands: it is shown only if they are still waiting
  // on the chat it belongs to, and never over a newer question.
  const viewing = useRef({ threadId, asking: false });
  useEffect(() => {
    viewing.current = { threadId, asking: asking.isPending };
  }, [threadId, asking.isPending]);

  useEffect(() => {
    if (!awaited) return;
    let stopped = false;
    const look = async () => {
      const landed = await findLateAnswer(awaited);
      if (stopped || !landed) return;
      setAwaited(null);
      const stillWaiting = !viewing.current.asking && viewing.current.threadId === awaited.askedIn;
      if (landed === "gone") {
        if (!stillWaiting) return;
        resetAsking();
        setNeverAnswered(true);
        setDraft((current) => current || awaited.question);
        return;
      }
      queryClient.setQueryData(assistantApi.ASSISTANT_THREAD_KEY(landed.id), landed);
      void queryClient.invalidateQueries({ queryKey: assistantApi.ASSISTANT_THREADS_KEY(projectId) });
      if (!stillWaiting) return;
      resetAsking();
      showThread(projectId, landed.id);
    };
    const polling = window.setInterval(() => void look(), LATE_ANSWER_POLL_MS);
    const givingUp = window.setTimeout(() => setAwaited(null), LATE_ANSWER_GIVE_UP_MS);
    return () => {
      stopped = true;
      window.clearInterval(polling);
      window.clearTimeout(givingUp);
    };
  }, [awaited, projectId, queryClient, resetAsking, showThread]);

  const handleSend = () => {
    const question = draft.trim();
    if (!question || asking.isPending) return;
    setDraft("");
    asking.mutate(question);
  };

  const handleOpenThread = (id: string | null) => {
    movedOn.current = asking.isPending;
    setHistoryOpen(false);
    asking.reset();
    setPendingQuestion(null);
    setLiveProposal(null);
    setNeverAnswered(false);
    showThread(projectId, id);
  };

  useEscapeKey(open, closeAssistant);

  const lastTurnId = turns.at(-1)?.id;
  useEffect(() => {
    const list = scroller.current;
    list?.scrollTo?.({ top: list.scrollHeight, behavior: "smooth" });
  }, [pendingQuestion, awaited, liveSteps.length, liveProposal, lastTurnId, thread.data]);

  // Guarded on the toggle so restoring a remembered open panel never steals the caret.
  useEffect(() => {
    if (open && toggledByUser) composer.current?.focus();
  }, [open, toggledByUser]);

  const awaitedHere = awaited && awaited.askedIn === threadId && !pendingQuestion ? awaited : null;
  const empty = turns.length === 0 && !pendingQuestion && !awaitedHere;

  return (
    <aside
      role="complementary"
      aria-label="Uncava Assistant"
      className="ms-2.5 flex h-full w-[400px] flex-none flex-col overflow-hidden rounded-[10px] border border-u-border-strong bg-u-surface"
    >
      <div className="flex-none border-b border-u-border-strong px-3 py-2.5">
        <div className="flex items-center gap-2">
          <span className="grid h-[26px] w-[26px] flex-none place-items-center rounded-[7px] bg-[linear-gradient(135deg,var(--color-u-inferred),var(--color-u-adjacent))] text-white">
            <Icon d={ICONS.sparkle} size={14} />
          </span>
          <span className="font-sans text-[13px] font-semibold text-u-text">Assistant</span>
          <button
            type="button"
            onClick={() => setHistoryOpen((current) => !current)}
            aria-expanded={historyOpen}
            className={cn(
              "ms-auto rounded-md px-2 py-1 font-sans text-[11.5px] text-u-text2 transition hover:bg-u-raised hover:text-u-text",
              historyOpen && "bg-u-raised text-u-text",
            )}
          >
            History
          </button>
          <button
            type="button"
            onClick={() => handleOpenThread(null)}
            title="New chat"
            aria-label="New chat"
            className="grid h-7 w-7 place-items-center rounded-md text-u-text3 transition hover:bg-u-raised hover:text-u-text"
          >
            <Icon d={ICONS.plus} size={15} />
          </button>
          <button
            type="button"
            onClick={closeAssistant}
            title="Close"
            aria-label="Close the assistant"
            className="grid h-7 w-7 place-items-center rounded-md text-u-text3 transition hover:bg-u-raised hover:text-u-text"
          >
            <Icon d={ICONS.close} size={15} />
          </button>
        </div>

        <div className="mt-2.5 flex w-fit max-w-full items-center gap-1.5 rounded-md bg-u-raised px-2 py-1 font-mono text-[11px] text-u-text3">
          <Icon d="M12 2 3 7l9 5 9-5-9-5Z" size={11} className="flex-none text-u-accent" />
          <span className="truncate">{contextLabel}</span>
        </div>
      </div>

      {historyOpen && (
        <div className="flex-none border-b border-u-border-strong bg-u-raised px-2 py-2">
          <p className="px-1.5 pb-1 font-mono text-[10.5px] uppercase tracking-[0.04em] text-u-text3">
            {assistantWording.text("assistantPanel.chatsInThisProject")}
          </p>
          {history.isLoading && <LinesSkeleton className="px-1.5 py-1" lines={2} />}
          {history.isError && (
            <p role="alert" className="px-1.5 py-1 font-sans text-xs text-u-offlimits">
              {messageFor(history.error)}
            </p>
          )}
          {history.data?.length === 0 && (
            <p className="px-1.5 py-1 font-sans text-xs text-u-text3">
              {assistantWording.text("assistantPanel.noChatsYet")}
            </p>
          )}
          <ul className="max-h-[220px] overflow-y-auto">
            {history.data?.map((summary) => (
              <li key={summary.id}>
                <button
                  type="button"
                  onClick={() => handleOpenThread(summary.id)}
                  className={cn(
                    "block w-full truncate rounded-md px-1.5 py-1.5 text-start font-sans text-xs text-u-text2 transition hover:bg-u-surface hover:text-u-text",
                    summary.id === threadId && "bg-u-surface font-medium text-u-text",
                  )}
                >
                  {summary.title}
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}

      <div ref={scroller} className="flex min-h-0 flex-1 flex-col gap-5 overflow-y-auto px-3 py-4">
        {thread.isLoading && <p className="my-auto text-center font-mono text-[11px] text-u-text3">Opening the chat…</p>}
        {thread.isError && (
          <p role="alert" className="font-sans text-[11.5px] text-u-offlimits">
            {messageFor(thread.error)}
          </p>
        )}

        {turns.map((turn) => (
          <div key={turn.id}>
            <AssistantTurnView
              turn={turn}
              projectId={projectId}
              answerable={turn.id === lastTurnId && !asking.isPending}
              onAnswer={(answers) => asking.mutate(answers)}
            />
          </div>
        ))}

        {pendingQuestion && (
          <div>
            <QuestionBubble question={pendingQuestion} />
            <AssistantSteps steps={withWritingStep(liveSteps)} />
            {liveProposal && liveProposal.companies.length > 0 && (
              <PreparingCard count={liveProposal.companies.length} />
            )}
          </div>
        )}

        {awaitedHere && <QuestionBubble question={awaitedHere.question} />}

        {(asking.isError || neverAnswered) && (
          <p role="alert" className="font-sans text-[11.5px] text-u-offlimits">
            {messageFor(asking.error ?? NEVER_ANSWERED)}
          </p>
        )}

        {empty && !threadId && (
          <AssistantStarters projectId={projectId} disabled={asking.isPending} onPick={(prompt) => asking.mutate(prompt)} />
        )}
      </div>

      <div className="flex-none border-t border-u-border-strong px-3 pb-3 pt-2.5">
        <div onMouseDown={focusFieldWithin} className="rounded-[10px] border border-u-border-strong bg-u-raised px-2.5 py-2">
          <textarea
            ref={composer}
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === "Enter" && !event.shiftKey) {
                event.preventDefault();
                handleSend();
              }
            }}
            placeholder={asking.isPending ? "Answering…" : "Ask for companies…"}
            rows={2}
            aria-label="Ask the assistant"
            className="w-full resize-none border-none bg-transparent font-sans text-[13px] leading-[1.5] text-u-text outline-none"
          />
          <div className="mt-1 flex items-center gap-2">
            <span className="font-mono text-[10px] text-u-text3">
              {asking.isPending ? "Answering…" : "Enter to send"}
            </span>
            <button
              type="button"
              onClick={handleSend}
              disabled={!draft.trim() || asking.isPending}
              aria-label="Send"
              title="Send"
              className="ms-auto grid h-[26px] w-[26px] place-items-center rounded-md border-none bg-[linear-gradient(135deg,var(--color-u-inferred),var(--color-u-adjacent))] transition disabled:opacity-40"
            >
              <Icon d={ICONS.arrowUp} size={13} className="text-white" />
            </button>
          </div>
        </div>
      </div>
    </aside>
  );
}
