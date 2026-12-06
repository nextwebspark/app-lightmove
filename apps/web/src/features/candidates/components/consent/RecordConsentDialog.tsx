import { useMutation } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { Button, Field, FormError, SegmentedControl, Select, TextArea, useToast } from "../../../../components/ui";
import { ConfirmDialog } from "../../../../components/ui/ConfirmDialog";
import { DateInput } from "../../../../components/ui/DateInput";
import { TimeInput } from "../../../../components/ui/TimeInput";
import { formatInstantDate, instantOf, wallClockOf } from "../../../../lib/datetime";
import { messageFor } from "../../../../lib/errorCodes";
import * as documentsApi from "../../api/documentsApi";
import * as poolApi from "../../api/poolApi";
import type { ConsentAnswer, ConsentChannel, ConsentPurpose, PersonRecord } from "../../api/types";
import { CONSENT_CHANNELS } from "../../lib/consentPreview";
import { candidatesWording } from "../../wording";

const PURPOSES: readonly { value: ConsentPurpose; label: string }[] = [
  { value: "mandate", label: "Considered for a position" },
  { value: "keep_on_file", label: "Keep on file for future roles" },
  { value: "share_with_client", label: "Share with a client" },
  { value: "marketing", label: "Career and market updates" },
];

const ANSWERS = [
  { value: "given", label: "Given" },
  { value: "declined", label: "Declined" },
  { value: "withdrawn", label: "Withdrawn" },
] as const;

type EvidenceKind = "none" | "file" | "words";

const EVIDENCE = [
  { value: "none", label: "Nothing" },
  { value: "file", label: "A file" },
  { value: "words", label: "Their words" },
] as const;

const MANDATE_MONTHS_AFTER_CLOSE = 12;
const EVIDENCE_WORDS_MAX = 4000;

function monthsAfter(instant: Date, months: number): string | null {
  return formatInstantDate(
    new Date(Date.UTC(instant.getUTCFullYear(), instant.getUTCMonth() + months, instant.getUTCDate(), 12)).toISOString(),
  );
}

/**
 * Record an answer (#1267, #1474; `Candidates.dc.html`'s `recordConsent`): the person answered another way — on a call,
 * in a meeting, in a message. The answer keeps when it came to the minute, how, what proves it (a file filed among their
 * documents as consent evidence, or their words) and the notice version they had; a consent for a position is one
 * answer per position ticked. Declining leaves them contactable: only Do not contact stops contact.
 */
export function RecordConsentDialog({
  person,
  keepOnFileMonths,
  noticeVersion,
  onClose,
  onRecorded,
}: {
  person: PersonRecord;
  keepOnFileMonths: number;
  /** The firm's notice version in force, which the answer is kept with; null before one is published. */
  noticeVersion: string | null;
  onClose: () => void;
  onRecorded: (record: PersonRecord) => void;
}) {
  const toast = useToast();
  const now = wallClockOf(new Date());
  const fileInput = useRef<HTMLInputElement>(null);
  // The file once uploaded, so a record that fails and is tried again never files a second copy.
  const uploaded = useRef<{ file: File; documentId: string } | null>(null);
  // An answer for a position is recorded only where the viewer works it, as the server asks.
  const positions = person.positions.filter((position) => position.workable);
  const [purpose, setPurpose] = useState<ConsentPurpose>("mandate");
  const [positionIds, setPositionIds] = useState<string[]>(() => (positions.length === 1 ? [positions[0].projectId] : []));
  const [sharePosition, setSharePosition] = useState(positions[0]?.projectId ?? "");
  const [answer, setAnswer] = useState<ConsentAnswer>("given");
  const [channel, setChannel] = useState<ConsentChannel>("phone");
  const [answeredOn, setAnsweredOn] = useState(now.date);
  const [answeredTime, setAnsweredTime] = useState(now.time);
  const [evidence, setEvidence] = useState<EvidenceKind>("none");
  const [file, setFile] = useState<File | null>(null);
  const [words, setWords] = useState("");
  const [error, setError] = useState<string | null>(null);

  const answeredAt = answeredOn && answeredTime ? instantOf(answeredOn, answeredTime) : null;
  const missing =
    purpose === "mandate" && positionIds.length === 0
      ? candidatesWording.text("recordConsentDialog.chooseAtLeastOnePosition")
      : purpose === "share_with_client" && !sharePosition
        ? candidatesWording.text("recordConsentDialog.chooseThePosition")
        : !answeredAt || answeredAt.getTime() > Date.now()
          ? candidatesWording.text("recordConsentDialog.chooseATimeInThe")
          : evidence === "file" && !file
            ? candidatesWording.text("recordConsentDialog.chooseAFileOrAttach")
            : evidence === "words" && !words.trim()
              ? candidatesWording.text("recordConsentDialog.typeWhatTheySaidOr")
              : null;

  const recording = useMutation({
    mutationFn: async () => {
      let documentId: string | null = null;
      if (evidence === "file" && file) {
        if (uploaded.current?.file !== file) {
          const upload = await documentsApi.uploadDocument({ kind: "person", personId: person.personId }, file, {
            category: "consent_evidence",
            asNewDocument: true,
          });
          uploaded.current = { file, documentId: upload.document.id };
        }
        documentId = uploaded.current.documentId;
      }
      return poolApi.recordConsent(person.personId, {
        purpose,
        answer,
        answeredAt: (answeredAt as Date).toISOString(),
        channel,
        projectId: purpose === "share_with_client" ? sharePosition : undefined,
        projectIds: purpose === "mandate" ? positionIds : undefined,
        evidence: documentId ? { documentId } : evidence === "words" ? { text: words.trim() } : undefined,
      });
    },
    onSuccess: (record) => {
      toast.success(purpose === "mandate" && positionIds.length > 1
        ? candidatesWording.text("recordConsentDialog.answersRecordedToast", {
          positionIdsCount: positionIds.length,
        })
        : candidatesWording.text("recordConsentDialog.answerRecordedToast"));
      onRecorded(record);
    },
    onError: (failure) => setError(messageFor(failure)),
  });

  const hint =
    answer !== "given" || !answeredAt
      ? null
      : purpose === "keep_on_file"
        ? candidatesWording.text("recordConsentDialog.validUntil", {
          monthsAfter: monthsAfter(answeredAt, keepOnFileMonths),
        })
        : purpose === "mandate"
          ? candidatesWording.text("recordConsentDialog.validWhileEachPositionIs", {
            mandateMonthsAfterClose: MANDATE_MONTHS_AFTER_CLOSE,
          })
          : null;
  const togglePosition = (projectId: string) =>
    setPositionIds((current) =>
      current.includes(projectId) ? current.filter((id) => id !== projectId) : [...current, projectId],
    );

  return (
    <ConfirmDialog
      open
      tone="primary"
      title={`Record an answer from ${person.fullName}`}
      confirmLabel="Record answer"
      pending={recording.isPending}
      confirmDisabled={missing !== null}
      onConfirm={() => recording.mutate()}
      onClose={onClose}
    >
      <FormError message={error} />
      <p>{candidatesWording.text("recordConsentDialog.useThisWhenTheyAnswered")}</p>
      <Field label="Purpose">
        <Select
          density="compact"
          className="w-auto"
          value={purpose}
          onChange={(event) => setPurpose(event.target.value as ConsentPurpose)}
        >
          {PURPOSES.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </Select>
      </Field>
      {purpose === "mandate" && (
        <fieldset className="mb-3.5 border-0 p-0">
          <legend className="mb-1.5 text-note font-medium text-u-text2">Positions</legend>
          {positions.length === 0 ? (
            <p className="text-note text-u-text3">
              {candidatesWording.text("recordConsentDialog.theyAreOnNoPosition")}
            </p>
          ) : (
            <div className="flex flex-col gap-1 rounded-u-chip border border-u-border bg-u-raised p-1.5">
              {positions.map((position) => (
                <label
                  key={position.projectId}
                  className="flex cursor-pointer items-center gap-2 rounded px-2 py-1.5 text-note text-u-text hover:bg-u-surface"
                >
                  <input
                    type="checkbox"
                    checked={positionIds.includes(position.projectId)}
                    onChange={() => togglePosition(position.projectId)}
                  />
                  <span className="min-w-0 flex-1 truncate">{position.positionTitle ?? "Position"}</span>
                </label>
              ))}
            </div>
          )}
        </fieldset>
      )}
      {purpose === "share_with_client" && (
        <Field label="Position">
          <Select
            density="compact"
            className="w-auto"
            value={sharePosition}
            onChange={(event) => setSharePosition(event.target.value)}
          >
            {positions.map((position) => (
              <option key={position.projectId} value={position.projectId}>
                {position.positionTitle ?? "Position"}
              </option>
            ))}
          </Select>
        </Field>
      )}
      <div className="mb-3.5">
        <div className="mb-1.5 text-note font-medium text-u-text2">Answer</div>
        <SegmentedControl label="Answer" options={ANSWERS} value={answer} onChange={setAnswer} />
        {hint && <p className="mt-1.5 font-mono text-meta text-u-text3">{hint}</p>}
      </div>
      <div className="flex flex-wrap gap-3">
        <Field label="How they answered">
          <Select
            density="compact"
            className="w-auto"
            value={channel}
            onChange={(event) => setChannel(event.target.value as ConsentChannel)}
          >
            {CONSENT_CHANNELS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="On">
          <DateInput value={answeredOn} max={now.date} onChange={setAnsweredOn} />
        </Field>
        <Field label="At">
          <TimeInput value={answeredTime} stepMinutes={5} ariaLabel="At" onChange={setAnsweredTime} />
        </Field>
      </div>
      <div className="mb-3.5">
        <div className="mb-1.5 text-note font-medium text-u-text2">Evidence</div>
        <SegmentedControl label="Evidence" options={EVIDENCE} value={evidence} onChange={setEvidence} />
        {evidence === "file" && (
          <div className="mt-2">
            <input
              ref={fileInput}
              type="file"
              aria-label="Evidence file"
              className="hidden"
              onChange={(event) => setFile(event.target.files?.[0] ?? null)}
            />
            {file ? (
              <div className="flex items-center gap-2 rounded-u-chip border border-u-border bg-u-raised px-2.5 py-2 text-note">
                <Icon d={ICONS.fileText} size={13} className="text-u-text3" />
                <span className="min-w-0 flex-1 truncate">{file.name}</span>
                <Button variant="ghost" size="xs" onClick={() => setFile(null)}>
                  Remove
                </Button>
              </div>
            ) : (
              <Button variant="secondary" size="sm" onClick={() => fileInput.current?.click()}>
                <Icon d={ICONS.fileText} size={13} />
                Choose a file
              </Button>
            )}
            <p className="mt-1.5 font-mono text-meta text-u-text3">
              {candidatesWording.text("recordConsentDialog.aPdfAnImageOr")}
            </p>
          </div>
        )}
        {evidence === "words" && (
          <TextArea
            aria-label="What they said"
            className="mt-2"
            rows={3}
            maxLength={EVIDENCE_WORDS_MAX}
            placeholder="What they said, in their words, for example a WhatsApp or LinkedIn message"
            value={words}
            onChange={(event) => setWords(event.target.value)}
          />
        )}
      </div>
      <div className="flex gap-2.5 rounded-u-chip border border-u-border bg-u-raised px-3 py-2.5 font-mono text-meta text-u-text2">
        <Icon d={ICONS.info} size={15} className="mt-px flex-none text-u-text3" />
        <span>
          {noticeVersion
            ? `The answer is kept with your privacy notice ${noticeVersion}. `
            : ""}
          Kept on their timeline and in the audit log, marked as recorded by hand.
        </span>
      </div>
      {missing && <p className="mt-2 text-note text-u-text3">{missing}</p>}
    </ConfirmDialog>
  );
}
