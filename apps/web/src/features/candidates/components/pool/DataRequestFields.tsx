import { Field, Input } from "../../../../components/ui";
import { DateInput } from "../../../../components/ui/DateInput";
import type { DataRequestDetails } from "../../api/types";
import { todayIso } from "../../lib/candidatePrivacy";
import { candidatesWording } from "../../wording";

const REFERENCE_MAX = 40;
const REFERENCE_SHAPE = /^[A-Za-z0-9][A-Za-z0-9._/#-]*$/;
/** A name part this short ("Al", "Li") matches too many codes to be told from one; the server draws the same line. */
const SHORTEST_NAME_PART = 3;

/**
 * The request an export or an erasure answers, logged on its audit line so the audit log doubles as the firm's record
 * of requests: the firm's own reference, held to a code's characters and refused when it holds any part of their name,
 * since the log outlives them, and the day it arrived, prefilled from their privacy page where they asked there.
 */
export function DataRequestFields({
  fullName,
  reference,
  receivedOn,
  prefilled,
  onReferenceChange,
  onReceivedOnChange,
}: {
  fullName: string;
  reference: string;
  /** ISO yyyy-MM-dd, or "". */
  receivedOn: string;
  /** The day shown came from their privacy page rather than the admin. */
  prefilled: boolean;
  onReferenceChange: (reference: string) => void;
  onReceivedOnChange: (isoDate: string) => void;
}) {
  const referenceProblem = referenceProblemOf(reference, fullName);
  return (
    <div className="mt-1 flex flex-col">
      <span className="type-label text-u-text3">Their request (optional)</span>
      <div className="mt-2 grid grid-cols-1 gap-x-3 sm:grid-cols-2">
        <Field label="Your reference" error={referenceProblem} hint="e.g. DSR-2026-014, never their name">
          <Input
            value={reference}
            onChange={(event) => onReferenceChange(event.target.value)}
            maxLength={REFERENCE_MAX}
            autoComplete="off"
            invalid={referenceProblem !== undefined}
          />
        </Field>
        <Field label="Received on" hint={prefilled ? candidatesWording.text("dataRequestFields.whenTheyAskedOnTheir") : undefined}>
          <DateInput value={receivedOn} max={todayIso()} onChange={onReceivedOnChange} />
        </Field>
      </div>
      <p className="-mt-2 text-note text-u-text3">{candidatesWording.text("dataRequestFields.bothGoInTheAudit")}</p>
    </div>
  );
}

export function referenceProblemOf(reference: string, fullName: string): string | undefined {
  const trimmed = reference.trim();
  if (trimmed === "") return undefined;
  if (!REFERENCE_SHAPE.test(trimmed)) return candidatesWording.text("dataRequestFields.lettersNumbersAndSymbolsOnly");
  return namesThem(trimmed, fullName) ? candidatesWording.text("dataRequestFields.useYourOwnReferenceNever") : undefined;
}

function namesThem(reference: string, fullName: string): boolean {
  const letters = folded(reference).replace(/[^a-z]/g, "");
  return folded(fullName)
    .split(/[^a-z]+/)
    .some((part) => part.length >= SHORTEST_NAME_PART && letters.includes(part));
}

function folded(text: string): string {
  return text.normalize("NFKD").replace(/\p{M}/gu, "").toLowerCase();
}

export function dataRequestOf(reference: string, receivedOn: string): DataRequestDetails {
  const trimmed = reference.trim();
  return { requestReference: trimmed === "" ? null : trimmed, requestReceivedOn: receivedOn === "" ? null : receivedOn };
}
