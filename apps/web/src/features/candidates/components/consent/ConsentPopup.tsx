import { useQueries, useQuery } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { Button, FormError, Modal, useToast } from "../../../../components/ui";
import { CheckBox } from "../../../../components/ui/FilterCheckRow";
import { useRadioGroupKeys } from "../../../../components/ui/useRadioGroupKeys";
import { ApiRequestError } from "../../../../lib/apiClient";
import { cn } from "../../../../lib/cn";
import { formatMonthYear, formatShortDate } from "../../../../lib/datetime";
import { listOfNames } from "../../../../lib/listOfNames";
import { codeOf, messageFor } from "../../../../lib/errorCodes";
import { NoteEditor, type NoteEditorHandle, type NoteEvidence } from "../../../notes/components/NoteEditor";
import { evidenceDocumentIdsOf } from "../../../notes/lib/noteEvidence";
import { plainEmailDoc } from "../../../notes/lib/noteMarkdown";
import { CONVERSATION_KEY, getConversation, type Conversation } from "../../../outreach/api/conversationApi";
import * as poolApi from "../../api/poolApi";
import type { PersonNoteKind, PersonRecord, RecordConsentChoicePayload } from "../../api/types";
import {
  CONSENT_LABELS,
  choiceRequestOf,
  consentChipLabelOf,
  consentHistoryLineOf,
  consentProofLineOf,
  consentTermsOf,
  type ConsentRoleOption,
  freshYesEndOf,
  namedRolesOf,
  isYes,
  markOfPick,
  pickLabelOf,
  PICKS_IN_A_POSITION,
  PICKS_ON_THE_PERSON,
  type ConsentMarkKind,
  type ConsentPick,
  type ConsentState,
} from "../../lib/consentChoice";
import { consentEvidenceUploader, MAX_CONSENT_EVIDENCE } from "../../lib/consentEvidence";
import { useRecordConsentChoice } from "../../lib/useConsentChoices";
import { isLogInFuture, logDetailsNow, logPayloadOf, WhenChip, type LogDetails } from "../LogDetailsFields";
import { NoteKindPicker } from "../NoteParts";
import { ConsentChip } from "./ConsentChip";
import { ConsentProof, ProofToggle } from "./ConsentProof";
import { ConsentMark } from "./ConsentMark";
import { RolePicker } from "./RolePicker";
import { candidatesWording } from "../../wording";

/** The firm's terms a fresh answer is given under. */
export interface ConsentTerms {
  keepOnFileMonths: number;
  /** Days before a yes for all roles ends that they are emailed; 0 never. */
  renewalDaysBefore: number;
  noticeVersion: string | null;
}

/** Where to look for their latest emailed reply: the person's row on each position the viewer can read. */
export interface ConsentReplySource {
  projectId: string;
  candidateId: string;
}

const PLACEHOLDERS: Record<PersonNoteKind, string> = {
  general: "What they agreed to, and how you know…",
  call: "What they said on the call, in their words if you can…",
  meeting: "Where you met, and what they agreed to…",
  email: "What they wrote, or quote their reply…",
  linkedin: "What they said on LinkedIn; paste a screenshot if you have one…",
  whatsapp: "What they said on WhatsApp; paste a screenshot if you have one…",
};

const PICKED: Record<ConsentMarkKind, string> = {
  all: "border-u-direct bg-u-direct text-u-surface",
  role: "border-u-direct bg-u-direct-tint text-u-direct",
  none: "border-u-text3 bg-u-raised text-u-text",
  declined: "border-u-offlimits bg-u-offlimits-tint text-u-offlimits",
};

const ANSWER_LABEL_ID = "consent-answer-label";
const PROOF_ID = "consent-popup-proof";
const COPY_BLOCK_ID = "consent-popup-copy-block";

/**
 * Consent (V280, `CandidatesConsentDialogs.dc.html`): one popup, four answers, and the proof written in the note
 * composer. From a position's card it is about that one role; from the person's chip, about all their roles or some
 * of them. Nothing is pre-selected, and Save stays off until the note holds words, a picture or a file.
 */
export function ConsentPopup({
  person,
  position,
  roles,
  positionCount,
  state,
  roleTitleOf,
  terms,
  replySources,
  copyBlockedBy = null,
  onAskByEmail,
  onSaved,
  onClose,
}: {
  person: { personId: string; fullName: string };
  /** Asked from one position: the answer is about that role. */
  position: { projectId: string; title: string; context: string | null } | null;
  /** Outside a position, the roles a yes to only some may tick. */
  roles: readonly ConsentRoleOption[];
  positionCount: number;
  state: ConsentState;
  roleTitleOf: (projectId: string) => string | null;
  terms: ConsentTerms;
  replySources: readonly ConsentReplySource[];
  /** Why "Email a copy" cannot go; null when it can. */
  copyBlockedBy?: string | null;
  /** Absent where the firm cannot send a request. */
  onAskByEmail?: () => void;
  onSaved?: (record: PersonRecord) => void;
  onClose: () => void;
}) {
  const toast = useToast();
  const first = person.fullName.split(" ")[0] ?? person.fullName;
  const now = state.kind;
  const locked = now === "declined";
  const picks = position ? PICKS_IN_A_POSITION : PICKS_ON_THE_PERSON;
  const nowPick: ConsentPick = !position && now === "role" ? "some" : now;

  const [pick, setPick] = useState<ConsentPick | null>(null);
  const [renewing, setRenewing] = useState(false);
  const [ticked, setTicked] = useState<string[]>([]);
  const [kind, setKind] = useState<PersonNoteKind>("general");
  const [when, setWhen] = useState<LogDetails>(() => logDetailsNow());
  const [body, setBody] = useState("");
  const [emailCopy, setEmailCopy] = useState(false);
  const [quoted, setQuoted] = useState(false);
  const [historyOpen, setHistoryOpen] = useState(false);
  const [proofOpen, setProofOpen] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const editorRef = useRef<NoteEditorHandle | null>(null);
  const [evidence] = useState<NoteEvidence>(() => ({
    upload: consentEvidenceUploader(person.personId),
    max: MAX_CONSENT_EVIDENCE,
    onLimit: () => toast.error(candidatesWording.text("consentPopup.addAtMostPicturesAndToast", {
      maxConsentEvidence: MAX_CONSENT_EVIDENCE,
    })),
    onError: (failure) => toast.error(messageFor(failure)),
  }));

  const noRoles = roles.length === 0;
  const choose = (next: ConsentPick) => {
    if (locked && next !== "declined") return;
    if (next === "some" && noRoles) return;
    setPick(next);
    setRenewing(false);
    setError(null);
  };
  const keys = useRadioGroupKeys(picks, pick, choose);

  const fixing = pick === "none" && now !== "none";
  const same = !!pick && !renewing && pick !== "some" && pick === nowPick;
  const inFuture = !fixing && isLogInFuture(when, kind);
  const hasProof = body.trim().length > 0;
  const runningEnd = now === "all" ? state.answer?.endsAt : null;
  const ends = freshYesEndOf(terms.keepOnFileMonths, runningEnd);
  const months = terms.keepOnFileMonths;
  // Narrowing a yes to every role names the roles that stay, the ones already held included.
  const sentRoles =
    now === "all"
      ? [...new Set([...state.roleIds.filter((id) => roles.some((role) => role.projectId === id)), ...ticked])]
      : ticked;
  // Clearing a yes to named roles names the ones the viewer works on; a role they are not on keeps its yes.
  const clearableRoles = state.roleIds.filter((id) => roles.some((role) => role.projectId === id));
  const titlesOf = (ids: readonly string[]) =>
    ids.map((id) => roles.find((role) => role.projectId === id)?.title ?? "").filter(Boolean);

  const saveBlock = !pick
    ? candidatesWording.text("consentPopup.chooseTheirAnswerFirst")
    : locked
      ? candidatesWording.text("consentPopup.onlyAnAdminCanUndo")
      : pick === "some" && sentRoles.length === 0
        ? clearableRoles.length > 0
          ? candidatesWording.text("consentPopup.tickARoleTheyHavent")
          : candidatesWording.text("consentPopup.tickAtLeastOneRole")
        : fixing && !position && now === "role" && clearableRoles.length === 0
          ? candidatesWording.text("consentPopup.youDontWorkOnAny")
          : same
            ? candidatesWording.text("consentPopup.thatIsAlreadyTheirAnswer")
            : !hasProof
              ? pick === "none"
                ? candidatesWording.text("consentPopup.sayWhatWasRecordedBy")
                : candidatesWording.text("consentPopup.writeWhatHappenedOrAdd")
              : inFuture
                ? candidatesWording.text("consentPopup.thisTimeHasntHappenedYet")
                : null;

  const saving = useRecordConsentChoice(person.personId);
  const save = () => {
    if (!pick || saveBlock || saving.isPending) return;
    setError(null);
    setFieldErrors({});
    const documentIds = evidenceDocumentIdsOf(body);
    const occurredAt = fixing ? null : logPayloadOf(when).occurredAt;
    const payload: RecordConsentChoicePayload = {
      ...choiceRequestOf(pick, now, position?.projectId ?? null, pick === "none" ? clearableRoles : sentRoles),
      note: {
        kind: fixing ? "general" : kind,
        body: body.trim(),
        ...(occurredAt ? { occurredAt } : {}),
      },
      ...(documentIds.length > 0 ? { documentIds } : {}),
      ...(isYes(pick) ? { emailCopy: emailCopy && copyBlockedBy === null } : {}),
    };
    const copying = isYes(pick) && emailCopy && copyBlockedBy === null;
    saving.mutate(payload, {
      onSuccess: (record) => {
        toast.success(
          pick === "declined"
            ? candidatesWording.text("consentPopup.declinedOnTheSuppressionListToast", { first })
            : pick === "none"
              ? candidatesWording.text("consentPopup.answerClearedBackToNoConsentToast", { first })
              : copying
                ? candidatesWording.text("consentPopup.consentSavedCopyOnItsWayToast", { first })
                : candidatesWording.text("consentPopup.consentSavedToast", { first }),
        );
        onSaved?.(record);
        onClose();
      },
      onError: (failure) => {
        setError(saveErrorOf(failure));
        setFieldErrors(failure instanceof ApiRequestError ? failure.fieldErrors : {});
      },
    });
  };

  const latestReply = useLatestEmailReply(replySources, kind === "email" && !!pick && !fixing && !quoted);
  const quote = () => {
    if (!latestReply || !editorRef.current) return;
    const by = `${first}, by email, ${formatShortDate(latestReply.at) ?? ""}`;
    editorRef.current.insertDoc({
      type: "doc",
      content: [
        {
          type: "blockquote",
          content: plainEmailDoc(`“${latestReply.text}”\n${by}`).content,
        },
      ],
    });
    setQuoted(true);
  };

  const history = useQuery({
    queryKey: poolApi.PERSON_HISTORY_KEY(person.personId),
    queryFn: ({ signal }) => poolApi.getPersonHistory(person.personId, signal),
  });
  const historyLines = (history.data?.entries ?? [])
    .map((entry) => ({ entry, line: consentHistoryLineOf(entry) }))
    .filter((item) => item.line !== null);

  const nowLabel = position ? CONSENT_LABELS[now] : consentChipLabelOf(state);
  const termsLine = consentTermsOf(state);
  const nowTitle =
    now === "all"
      ? `${CONSENT_LABELS.all}. ${termsLine}.`
      : now === "role"
        ? position
          ? `${nowLabel}. ${termsLine}.`
          : `${nowLabel} only: ${namedRolesOf(state, roleTitleOf)}. ${termsLine}.`
        : now === "declined"
          ? "Declined. Never ends."
          : "No consent yet.";
  const nowLine =
    now === "none"
      ? state.asked
        ? `${termsLine}, back to No consent yet.`
        : state.endedAt
          ? `${termsLine}. Record a fresh yes below, or ask them again.`
          : "Record what they said below, or ask them by email."
      : [
          state.answer || now !== "declined" ? `${consentProofLineOf(state)}.` : "",
          now === "all" && !state.renewalAskedAt ? `A fresh yes restarts the ${months} months.` : "",
          now === "declined" ? "Only an admin can undo it, from the suppression list." : "",
        ]
          .filter(Boolean)
          .join(" ");
  const proofNoteId = now !== "none" ? (state.answer?.noteId ?? null) : null;

  const told = toldOf({
    pick,
    now,
    same,
    renewing,
    fixing,
    first,
    months,
    ends,
    renewalDaysBefore: terms.renewalDaysBefore,
    positionTitle: position?.title ?? null,
    someRoles: someRolesToldOf({
      now,
      tickedTitles: titlesOf(ticked),
      keptTitles: titlesOf(sentRoles),
      heldRolesInWords: now === "role" ? namedRolesOf(state, roleTitleOf) : "",
    }),
  });
  const showComposer = !!pick && !locked && !same;
  const proofTitle = fixing
    ? "What was wrong? (required)"
    : pick === "declined"
      ? "How they said no"
      : "How they said yes";
  const placeholder = fixing
    ? "e.g. Recorded on the wrong person."
    : pick === "declined"
      ? "e.g. On the call they asked us not to contact them again."
      : PLACEHOLDERS[kind];
  return (
    <Modal
      open
      onClose={onClose}
      dismissible={!saving.isPending}
      closeButton
      title={`Consent from ${person.fullName}`}
      subtitle={
        position
          ? [position.title, position.context].filter(Boolean).join(" · ")
          : `About ${first}, on ${positionCount === 1 ? "1 position" : `${positionCount} positions`}`
      }
      headerAside={<ConsentChip kind={now} label={nowLabel} size="md" />}
      className="md:w-[760px]"
      footer={
        <div className="flex w-full flex-col gap-3">
          {locked && (
            <p className="text-meta text-u-text3">{candidatesWording.text("consentPopup.declinedNeverEndsOnlyAn")}</p>
          )}
          <div className="flex items-center gap-2">
            {onAskByEmail && !locked && (
              <button
                type="button"
                onClick={onAskByEmail}
                className="text-note font-semibold text-u-accent hover:underline"
              >
                Ask by email instead
              </button>
            )}
            <span className="flex-1" />
            <Button variant="secondary" disabled={saving.isPending} onClick={onClose}>
              Cancel
            </Button>
            <Button
              variant={pick === "declined" ? "danger" : "primary"}
              disabled={!!saveBlock}
              loading={saving.isPending}
              title={saveBlock ?? undefined}
              onClick={save}
            >
              Save
            </Button>
          </div>
        </div>
      }
    >
      <div className="flex flex-col gap-4 pb-2">
        <FormError message={error} />
        <div aria-label="Current answer" className="overflow-hidden rounded-u-card border border-u-border bg-u-raised">
          <div className="flex flex-wrap items-center gap-x-2.5 gap-y-2 px-3 py-2">
            <span className="min-w-0 flex-1 text-note text-u-text2">
              <b className="font-semibold text-u-text">{nowTitle}</b> {nowLine}
            </span>
            {proofNoteId && (
              <ProofToggle open={proofOpen} onToggle={() => setProofOpen((open) => !open)} controls={PROOF_ID} />
            )}
            {now === "all" && (
              <Button
                variant="secondary"
                size="xs"
                title={`Record a fresh yes: the ${months} months start again from today`}
                onClick={() => {
                  setPick("all");
                  setRenewing(true);
                }}
              >
                Renew
              </Button>
            )}
          </div>
          {proofNoteId && proofOpen && (
            <ConsentProof
              id={PROOF_ID}
              scope={{ kind: "person", personId: person.personId }}
              noteId={proofNoteId}
              className="border-t border-u-border bg-u-surface px-4 py-3.5"
            />
          )}
        </div>

        <div>
          <div id={ANSWER_LABEL_ID} className="mb-2 type-micro-label text-u-text3">
            Their answer
          </div>
          <div
            ref={keys.ref}
            onKeyDown={keys.onKeyDown}
            role="radiogroup"
            aria-labelledby={ANSWER_LABEL_ID}
            className="flex flex-wrap gap-1.5"
          >
            {picks.map((option) => {
              const on = pick === option;
              const mark = markOfPick(option);
              const off = (locked && option !== "declined") || (option === "some" && noRoles);
              return (
                <button
                  key={option}
                  type="button"
                  role="radio"
                  aria-checked={on}
                  aria-disabled={off || undefined}
                  title={
                    option === "some" && noRoles
                      ? "None of their positions is one you work on, so none can be named here"
                      : undefined
                  }
                  tabIndex={on || (pick === null && option === picks[0]) ? 0 : -1}
                  onClick={() => choose(option)}
                  className={cn(
                    "inline-flex h-7.5 items-center gap-1.5 rounded-full border px-3 font-mono text-meta font-semibold",
                    on ? PICKED[mark] : "border-u-border-strong bg-u-surface text-u-text2 hover:border-u-text3",
                    off ? "cursor-not-allowed opacity-50" : "cursor-pointer",
                  )}
                >
                  <ConsentMark kind={mark} size={9} onChip={on} />
                  {pickLabelOf(option)}
                  {option === nowPick && (
                    <span className={cn("font-normal", on ? "opacity-75" : "text-u-text3")}>now</span>
                  )}
                </button>
              );
            })}
          </div>
          {!position && pick === "some" && !locked && (
            <RolePicker
              roles={roles}
              held={state.roleIds}
              ticked={ticked}
              onTicked={setTicked}
              hiddenCount={Math.max(0, positionCount - roles.length)}
              error={fieldErrors.projectIds ?? null}
            />
          )}
          {told && <p className="mt-2 text-note text-u-text2">{told}</p>}
        </div>

        {showComposer && (
          <div aria-label="Proof" role="group" className="flex flex-col gap-2.5">
            <div className="flex items-baseline gap-2">
              <span className="type-micro-label text-u-text3">{proofTitle}</span>
              <span className="font-mono text-meta text-u-text3">
                {candidatesWording.text("consentPopup.theSameComposerAsEvery")}
              </span>
            </div>
            <div>
              <NoteEditor
                roomy
                value={body}
                format="markdown"
                onChange={setBody}
                teammates={null}
                ariaLabel={proofTitle}
                placeholder={placeholder}
                onSubmit={save}
                submitLabel="Save"
                canSubmit={!saveBlock && !saving.isPending}
                expandTitle={`Consent from ${person.fullName}`}
                editorRef={editorRef}
                evidence={evidence}
                header={
                  fixing ? undefined : (
                    <div className="flex items-start gap-3">
                      <div className="min-w-0 flex-1">
                        <NoteKindPicker value={kind} onChange={setKind} label="How it happened" />
                      </div>
                      <span className="flex-none">
                        <WhenChip value={when} invalid={inFuture} onChange={setWhen} />
                      </span>
                    </div>
                  )
                }
              />
              {latestReply && (
                <div className="mt-2 flex items-center gap-2 rounded-md bg-u-raised px-2.5 py-1.5 text-note text-u-text2">
                  <Icon d={ICONS.mail} size={13} className="flex-none text-u-text3" />
                  <span className="min-w-0 flex-1 truncate">
                    {first}&apos;s latest reply, {formatShortDate(latestReply.at)}: &ldquo;
                    {latestReply.text}&rdquo;
                  </span>
                  <button
                    type="button"
                    onClick={quote}
                    className="flex-none text-note font-semibold text-u-accent hover:underline"
                  >
                    Quote it
                  </button>
                </div>
              )}
            </div>
            {(fieldErrors["note.body"] || fieldErrors["note.occurredAt"] || fieldErrors.documentIds) && (
              <p role="alert" className="text-meta text-u-offlimits">
                {fieldErrors["note.body"] ?? fieldErrors["note.occurredAt"] ?? fieldErrors.documentIds}
              </p>
            )}
            {isYes(pick) && (
              <div className="flex flex-col gap-0.5">
                <button
                  type="button"
                  role="checkbox"
                  aria-checked={emailCopy && copyBlockedBy === null}
                  disabled={copyBlockedBy !== null}
                  aria-describedby={copyBlockedBy !== null ? COPY_BLOCK_ID : undefined}
                  onClick={() => setEmailCopy((current) => !current)}
                  className="flex items-center gap-2 text-start text-note text-u-text2 disabled:cursor-not-allowed disabled:opacity-50"
                >
                  <CheckBox checked={emailCopy && copyBlockedBy === null} size="sm" />
                  Email {first} a copy, with a link to change their mind
                </button>
                {copyBlockedBy !== null && (
                  <p id={COPY_BLOCK_ID} className="ps-6 font-mono text-meta text-u-text3">
                    {copyBlockedBy}
                  </p>
                )}
              </div>
            )}
            {pick === "declined" && (
              <div
                role="alert"
                className="rounded-u-card border border-u-offlimits/35 bg-u-offlimits-tint px-3 py-2 text-note text-u-text2"
              >
                <b className="text-u-offlimits">Do not contact, everywhere.</b> {first} goes on the suppression list: no
                email, call or sequence on any position, and hidden from every client. It never ends; only an admin can
                undo it. No email is sent.
              </div>
            )}
          </div>
        )}

        {historyLines.length > 0 && (
          <div className="border-t border-u-border pt-2.5">
            <button
              type="button"
              aria-expanded={historyOpen}
              onClick={() => setHistoryOpen((open) => !open)}
              className="flex items-center gap-1.5 type-micro-label text-u-text3 hover:text-u-text"
            >
              <Icon
                d={ICONS.chevronDown}
                size={12}
                className={cn("flex-none transition-transform", !historyOpen && "-rotate-90")}
              />
              History · {historyLines.length}
            </button>
            {historyOpen && (
              <ul className="mt-2 flex flex-col gap-1.5">
                {historyLines.map(({ entry, line }) =>
                  line ? (
                    <li key={entry.id} className="flex items-baseline gap-2 text-note text-u-text2">
                      <ConsentMark kind={line.mark} size={8} />
                      <span className="min-w-0 flex-1">{line.line}</span>
                      <span className="flex-none font-mono text-meta text-u-text3">
                        {formatShortDate(entry.occurredAt)}
                      </span>
                    </li>
                  ) : null,
                )}
              </ul>
            )}
          </div>
        )}
      </div>
    </Modal>
  );
}

function toldOf({
  pick,
  now,
  same,
  renewing,
  fixing,
  first,
  months,
  ends,
  renewalDaysBefore,
  positionTitle,
  someRoles,
}: {
  pick: ConsentPick | null;
  now: ConsentMarkKind;
  same: boolean;
  renewing: boolean;
  fixing: boolean;
  first: string;
  months: number;
  ends: Date;
  renewalDaysBefore: number;
  positionTitle: string | null;
  someRoles: string;
}): string {
  if (!pick || now === "declined") return "";
  if (same) {
    return `That is already their answer.${pick === "all" ? " Renew records a fresh yes." : ""}${pick === "none" ? " To ask them, use Ask by email instead." : ""}`;
  }
  const endMonth = formatMonthYear(ends) ?? "";
  if (renewing) return candidatesWording.text("consentPopup.aFreshYesTheMonths", { months, endMonth });
  const narrows = now === "all" ? " Their yes for all roles ends." : "";
  switch (pick) {
    case "all":
      return `Contact ${first} about any role, now or later, and show their profile to each role's client. Ends ${endMonth}, ${months} months from today${renewalDaysBefore > 0 ? `; we email them ${renewalDaysBefore} days before` : ""}.${now === "role" ? " Their yes for named roles still runs." : ""}`;
    case "role":
      return `Contact them about ${positionTitle ? `the ${positionTitle} search` : "this search"}, and show their profile to its client, while it is open and 12 months after it closes.${narrows}`;
    case "some":
      return someRoles;
    case "none":
      return fixing
        ? candidatesWording.text("consentPopup.recordedByMistakeTheirAnswer")
        : "";
    case "declined":
      return candidatesWording.text("consentPopup.doesntWantToBeContacted", { first });
  }
}

/**
 * A yes to only some roles in words. Narrowing a yes for all roles names every role that stays; otherwise it names the
 * roles it adds, and the ones their yes already covers still run.
 */
function someRolesToldOf({
  now,
  tickedTitles,
  keptTitles,
  heldRolesInWords,
}: {
  now: ConsentMarkKind;
  tickedTitles: readonly string[];
  keptTitles: readonly string[];
  heldRolesInWords: string;
}): string {
  const lasts = "each while its search is open and 12 months after it closes.";
  if (now === "all") {
    const kept = keptTitles.length > 0 ? `Only ${listOfNames(keptTitles)}` : "Only the roles you tick";
    return `${kept}, ${lasts} Their yes for all roles ends.`;
  }
  const adds = tickedTitles.length > 0 ? `Adds ${listOfNames(tickedTitles)}` : "Only the roles you tick";
  const stillRuns = now === "role" && heldRolesInWords ? ` Their yes for ${heldRolesInWords} still runs.` : "";
  return `${adds}, ${lasts}${stillRuns}`;
}

function saveErrorOf(error: unknown): string {
  switch (codeOf(error)) {
    case "CONSENT_REQUESTS_OFF":
      return candidatesWording.text("consentPopup.thisWorkspaceNoLongerTracks");
    case "VALIDATION_FAILED":
      return candidatesWording.text("consentPopup.checkWhatIsMarkedBelow");
    default:
      return messageFor(error);
  }
}

/**
 * Their newest emailed reply across the positions given, read from each position's Outreach only once Email is the
 * kind: offered once, as words to quote. A position the viewer cannot read simply offers nothing.
 */
function useLatestEmailReply(
  sources: readonly ConsentReplySource[],
  enabled: boolean,
): { at: string; text: string } | null {
  const reads = useQueries({
    queries: sources.map((source) => ({
      queryKey: CONVERSATION_KEY(source.projectId, source.candidateId),
      queryFn: ({ signal }) => getConversation(source.projectId, source.candidateId, signal),
      enabled,
      retry: false,
    })),
  });
  if (!enabled) return null;
  return reads.reduce<{ at: string; text: string } | null>((best, read) => {
    const reply = latestReplyIn(read.data);
    return reply && (!best || Date.parse(reply.at) > Date.parse(best.at)) ? reply : best;
  }, null);
}

function latestReplyIn(conversation: Conversation | undefined): { at: string; text: string } | null {
  for (const event of conversation?.events ?? []) {
    if (event.type !== "MESSAGE") continue;
    const { message } = event;
    if (message.direction === "INBOUND" && message.channel === "EMAIL" && message.text?.trim()) {
      return { at: message.at, text: message.text.trim() };
    }
  }
  return null;
}
