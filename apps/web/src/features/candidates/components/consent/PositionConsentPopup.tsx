import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import * as poolApi from "../../api/poolApi";
import type { PersonRecord } from "../../api/types";
import {
  AskConsentByEmailDialog,
  askConsentPersonOf,
} from "./AskConsentByEmailDialog";
import { ConsentPopup } from "./ConsentPopup";
import { consentStateOf, emailCopyBlockOf } from "../../lib/consentChoice";
import { useConsentTracking } from "../../lib/useConsentTracking";

/** The position a consent answer is recorded on, as the popup's context line names it. */
export interface ConsentPosition {
  projectId: string;
  title: string;
  /** The business unit, in the workspace's own word. */
  context: string | null;
}

/**
 * The consent popup opened from inside a position (`PositionShareDialogs.dc.html`, `cpop`): about this one role, with
 * Ask by email instead behind it. The person's record is read first, for their answers, history and contacts.
 * Staff-only; a client seat never opens it.
 */
export function PositionConsentPopup({
  position,
  personId,
  onSaved,
  onClose,
}: {
  position: ConsentPosition;
  personId: string;
  onSaved?: (record: PersonRecord | null) => void;
  onClose: () => void;
}) {
  const tracking = useConsentTracking();
  const [asking, setAsking] = useState(false);
  const record = useQuery({
    queryKey: poolApi.PERSON_RECORD_KEY(personId),
    queryFn: ({ signal }) => poolApi.getPerson(personId, signal),
  });
  const person = record.data;
  const firm = tracking.firm;
  if (!tracking.on || !firm || !person) return null;

  if (asking) {
    return (
      <AskConsentByEmailDialog
        target={{ kind: "person", person: askConsentPersonOf(person), projectId: position.projectId }}
        firm={firm}
        onClose={onClose}
        onSent={(sent) => onSaved?.(sent)}
      />
    );
  }

  const here = person.positions.find((each) => each.projectId === position.projectId);
  const workable = person.positions.filter((each) => each.workable);
  return (
    <ConsentPopup
      person={{ personId: person.personId, fullName: person.fullName }}
      position={position}
      roles={workable.map((each) => ({
        projectId: each.projectId,
        title: each.positionTitle ?? "Untitled position",
        detail: each.positionArchived ? "Closed" : (each.statusLabel ?? null),
        closed: each.positionArchived === true,
      }))}
      positionCount={person.positions.length}
      state={consentStateOf(person.privacy, position.projectId)}
      roleTitleOf={(id) => person.positions.find((each) => each.projectId === id)?.positionTitle ?? null}
      terms={{
        keepOnFileMonths: firm.keepOnFileMonths,
        renewalDaysBefore: firm.renewalDaysBefore,
        noticeVersion: firm.noticeVersion,
      }}
      replySources={here?.workable ? [{ projectId: here.projectId, candidateId: here.candidateId }] : []}
      copyBlockedBy={emailCopyBlockOf(person, firm.readyForNotices)}
      onAskByEmail={tracking.canAsk ? () => setAsking(true) : undefined}
      onSaved={onSaved}
      onClose={onClose}
    />
  );
}
