import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useOutletContext } from "react-router-dom";
import type { ProjectOutletContext } from "../../../../components/layout/ProjectLayout";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { cn } from "../../../../lib/cn";
import * as poolApi from "../../api/poolApi";
import type { PersonRecord } from "../../api/types";
import { ConsentMark } from "./ConsentMark";
import {
  CONSENT_LABELS,
  CONSENT_SHORT_LABELS,
  consentStateOf,
  consentTermsOf,
  type ConsentMarkKind,
} from "../../lib/consentChoice";
import { useConsentTracking } from "../../lib/useConsentTracking";
import { PositionConsentPopup } from "./PositionConsentPopup";

const BUTTON_TONES: Record<ConsentMarkKind, string> = {
  all: "border-u-direct bg-u-direct text-u-surface",
  role: "border-u-direct-tint bg-u-direct-tint text-u-direct",
  none: "border-u-border bg-u-surface text-u-text2",
  declined: "border-u-offlimits-tint bg-u-offlimits-tint text-u-offlimits",
};

/**
 * The record header's consent button, beside the status dropdown and the same height (`PositionExecutiveDrawer.dc.html`):
 * the answer on this position, opening the consent popup. Draws nothing until the firm is known to track consent and
 * the person is read. Staff-only: never render it for a client seat.
 */
export function PositionConsentButton({
  projectId,
  personId,
  className,
}: {
  projectId: string;
  personId: string;
  className?: string;
}) {
  const tracking = useConsentTracking();
  const outlet = useOutletContext<ProjectOutletContext | undefined>();
  const [isOpen, setOpen] = useState(false);
  const person = useQuery({
    queryKey: poolApi.PERSON_RECORD_KEY(personId),
    queryFn: ({ signal }) => poolApi.getPerson(personId, signal),
    enabled: tracking.on,
  });
  if (!tracking.on || !person.data) return null;

  const state = consentStateOf(person.data.privacy, projectId);
  const label = CONSENT_LABELS[state.kind];
  return (
    <>
      <button
        type="button"
        aria-haspopup="dialog"
        aria-label={`Consent: ${label}. Change or see the proof`}
        title={[label, consentTermsOf(state)].filter(Boolean).join(" · ")}
        onClick={() => setOpen(true)}
        className={cn(
          "inline-flex h-7 flex-none items-center gap-[7px] whitespace-nowrap rounded-u-control border ps-2.5 pe-[9px] text-note font-medium hover:brightness-105",
          BUTTON_TONES[state.kind],
          className,
        )}
      >
        <ConsentMark kind={state.kind} size={8} onChip />
        {CONSENT_SHORT_LABELS[state.kind]}
        <Icon d={ICONS.chevronDown} size={12} className="flex-none opacity-70" />
      </button>
      {isOpen && (
        <PositionConsentPopup
          position={{
            projectId,
            title: outlet?.project.positionTitle ?? "This position",
            context: outlet?.project.clientName ?? null,
          }}
          personId={personId}
          onClose={() => setOpen(false)}
        />
      )}
    </>
  );
}

/** An "Also on" position's consent mark in the record rail: the person's answer as it stands on that position. */
export function AlsoOnConsentMark({
  person,
  projectId,
  positionTitle,
}: {
  person: PersonRecord;
  projectId: string;
  positionTitle: string;
}) {
  const tracking = useConsentTracking();
  if (!tracking.on) return null;
  const kind = consentStateOf(person.privacy, projectId).kind;
  const label = `Consent on ${positionTitle}: ${CONSENT_LABELS[kind]}`;
  return (
    <span role="img" aria-label={label} title={label} className="grid size-4 flex-none place-items-center">
      <ConsentMark kind={kind} size={9} />
    </span>
  );
}
