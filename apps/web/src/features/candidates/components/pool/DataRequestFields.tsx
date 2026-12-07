import { Field, Input } from "../../../../components/ui";
import { DateInput } from "../../../../components/ui/DateInput";
import type { DataRequestDetails } from "../../api/types";

const REFERENCE_MAX = 40;
const REFERENCE_SHAPE = /^[A-Za-z0-9][A-Za-z0-9._/#-]*$/;

/**
 * The request an export or an erasure answers, logged on its audit line so the audit log doubles as the firm's record
 * of requests: the firm's own reference, held to a code's characters since the log never names a person, and the day
 * it arrived, prefilled from their privacy page where they asked there.
 */
export function DataRequestFields({
  reference,
  receivedOn,
  prefilled,
  onReferenceChange,
  onReceivedOnChange,
}: {
  reference: string;
  /** ISO yyyy-MM-dd, or "". */
  receivedOn: string;
  /** The day shown came from their privacy page rather than the admin. */
  prefilled: boolean;
  onReferenceChange: (reference: string) => void;
  onReceivedOnChange: (isoDate: string) => void;
}) {
  return (
    <div className="mt-1 flex flex-col">
      <span className="type-label text-u-text3">Their request (optional)</span>
      <div className="mt-2 grid grid-cols-1 gap-x-3 sm:grid-cols-2">
        <Field label="Your reference" error={referenceProblemOf(reference)} hint="e.g. DSR-2026-014, never their name">
          <Input
            value={reference}
            onChange={(event) => onReferenceChange(event.target.value)}
            maxLength={REFERENCE_MAX}
            autoComplete="off"
            invalid={referenceProblemOf(reference) !== undefined}
          />
        </Field>
        <Field label="Received on" hint={prefilled ? "When they asked on their privacy page" : undefined}>
          <DateInput value={receivedOn} max={todayIso()} onChange={onReceivedOnChange} />
        </Field>
      </div>
      <p className="-mt-2 text-note text-u-text3">Both go in the audit log beside this, as your record of the request.</p>
    </div>
  );
}

export function referenceProblemOf(reference: string): string | undefined {
  const trimmed = reference.trim();
  return trimmed === "" || REFERENCE_SHAPE.test(trimmed) ? undefined : "Letters, numbers and . _ / # - only";
}

export function dataRequestOf(reference: string, receivedOn: string): DataRequestDetails {
  const trimmed = reference.trim();
  return { requestReference: trimmed === "" ? null : trimmed, requestReceivedOn: receivedOn === "" ? null : receivedOn };
}

function todayIso(now: Date = new Date()): string {
  return new Date(now.getTime() - now.getTimezoneOffset() * 60_000).toISOString().slice(0, 10);
}
