import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useOutletContext } from "react-router-dom";
import type { ProjectOutletContext } from "../../../components/layout/ProjectLayout";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Toggle, useToast } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import * as poolApi from "../../candidates/api/poolApi";
import { ConsentMark } from "../../candidates/components/consent/ConsentMark";
import {
  CONSENT_LABELS,
  CONSENT_SHORT_LABELS,
  consentProofLineOf,
  consentStateOf,
  consentTermsOf,
  markKindOf,
  type ConsentMarkKind,
} from "../../candidates/lib/consentChoice";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import * as pipelineApi from "../api/pipelineApi";
import { declinedHiddenTitleOf } from "../lib/positionConsent";
import { useCardConsents } from "../lib/useCardConsents";
import { useClientVisibility } from "../lib/usePipelineWrites";
import { ConsentPromptDialog } from "./ConsentPromptDialog";
import { PositionConsentPopup } from "../../candidates/components/consent/PositionConsentPopup";
import { pipelineWording } from "../wording";

const CLIENT_VISIBLE_HINT = "Client-visible profile only. Emails and private notes remain internal.";
const DECLINED_EVERYWHERE = "Declined: hidden from every client until an admin undoes it.";

const PILL_TONES: Record<ConsentMarkKind, string> = {
  all: "border-u-direct bg-u-direct text-u-surface",
  role: "border-transparent bg-u-direct-tint text-u-direct",
  none: "border-u-border-strong bg-transparent text-u-text2",
  declined: "border-transparent bg-u-offlimits-tint text-u-offlimits",
};

/**
 * Whether the client sees this executive, switched in place, and where the firm tracks consent, their answer on this
 * position: the record rail's Consent row with its proof line (`PositionExecutiveRail.dc.html`), or Outreach's chip
 * (`Outreach.dc.html`). A Declined locks the switch off; a firm that tracks consent is warned before showing someone with no yes.
 * `onChanged` hears the saved value so the caller's own read holds the switch's new place. Staff-only.
 */
export function ClientVisibleSwitch({
  projectId,
  candidateId,
  personId,
  fullName,
  clientVisible,
  consentDisplay,
  onChanged,
}: {
  projectId: string;
  candidateId: string;
  personId: string;
  fullName: string;
  clientVisible: boolean;
  consentDisplay: "row" | "chip";
  onChanged: (clientVisible: boolean) => void;
}) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const clientVisibility = useClientVisibility(projectId);
  const consents = useCardConsents(projectId);
  const outlet = useOutletContext<ProjectOutletContext | undefined>();
  const vocabulary = useWorkspaceVocabulary();
  const [prompting, setPrompting] = useState(false);
  const [recording, setRecording] = useState(false);
  const person = useQuery({
    queryKey: poolApi.PERSON_RECORD_KEY(personId),
    queryFn: ({ signal }) => poolApi.getPerson(personId, signal),
    enabled: consents.on,
  });

  const consentRow = consents.rowOf(candidateId);
  const rowKind = markKindOf(consentRow?.standing);
  const state = consents.on && person.data ? consentStateOf(person.data.privacy, projectId) : null;
  const kind = state?.kind ?? rowKind;
  const locked = consents.on && (rowKind === "declined" || kind === "declined");

  const showToClient = (checked: boolean, onShown?: () => void) =>
    clientVisibility.mutate(
      { candidateId, clientVisible: checked },
      {
        onSuccess: (saved) => {
          onChanged(saved.clientVisible);
          onShown?.();
        },
      },
    );
  const shown = locked
    ? false
    : clientVisibility.isPending
      ? (clientVisibility.variables?.clientVisible ?? clientVisible)
      : clientVisible;
  const lockedWhy = consentDisplay === "row" ? declinedHiddenTitleOf(consentRow) : DECLINED_EVERYWHERE;
  const terms = state ? consentTermsOf(state) : "";
  const title = [CONSENT_LABELS[kind], terms].filter(Boolean).join(" · ");
  const position = {
    projectId,
    title: outlet?.project.positionTitle ?? "This position",
    context: outlet?.project.clientName ?? null,
  };

  return (
    <div>
      <div className="flex items-center gap-2" title={locked ? lockedWhy : CLIENT_VISIBLE_HINT}>
        <Icon d={ICONS.eye} size={14} className="text-u-text3" />
        <span className="text-body text-u-text">Client visible</span>
        <Icon d={ICONS.info} size={13} className="text-u-text3" />
        <span className={cn("ms-auto", locked && "opacity-45")}>
          <Toggle
            checked={shown}
            label="Client visible"
            disabled={locked || clientVisibility.isPending}
            onChange={(checked) => {
              if (checked && consents.asksBeforeShowing && kind === "none") setPrompting(true);
              else showToClient(checked);
            }}
          />
        </span>
      </div>
      {locked ? (
        <p className="mt-1 text-meta text-u-text3">{lockedWhy}</p>
      ) : (
        <p className="sr-only">{CLIENT_VISIBLE_HINT}</p>
      )}

      {consents.on && consentDisplay === "row" && (
        <>
          <div className="mt-3 flex items-center gap-2">
            <Icon d={ICONS.shield} size={14} className="flex-none text-u-text3" />
            <span className="text-body text-u-text">Consent</span>
            <button
              type="button"
              aria-haspopup="dialog"
              aria-label={`Consent: ${title}. Change or see the proof`}
              title={title}
              onClick={() => setRecording(true)}
              className={cn(
                "ms-auto inline-flex h-6.5 flex-none items-center gap-1.5 whitespace-nowrap rounded-full border ps-2.5 pe-2 font-mono text-meta font-semibold hover:brightness-105",
                PILL_TONES[kind],
              )}
            >
              <ConsentMark kind={kind} size={8} onChip />
              {CONSENT_SHORT_LABELS[kind]}
              <Icon d={ICONS.chevronDown} size={11} className="flex-none opacity-70" />
            </button>
          </div>
          {state && <p className="mt-1 font-mono text-meta text-u-text3">{consentProofLineOf(state)}</p>}
        </>
      )}
      {consents.on && consentDisplay === "chip" && (
        <button
          type="button"
          aria-haspopup="dialog"
          aria-label={`Consent: ${title}. Change or see the proof`}
          title={[CONSENT_SHORT_LABELS[kind], state ? consentProofLineOf(state) : "", terms].filter(Boolean).join(" · ")}
          onClick={() => setRecording(true)}
          className={cn(
            "mt-2 inline-flex h-6 items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 font-mono text-meta font-semibold hover:brightness-105",
            PILL_TONES[kind],
          )}
        >
          <ConsentMark kind={kind} size={8} onChip />
          {CONSENT_SHORT_LABELS[kind]}
        </button>
      )}

      {prompting && (
        <ConsentPromptDialog
          projectId={projectId}
          personId={personId}
          fullName={fullName}
          asked={!!state?.asked || consentRow?.standing === "asked"}
          onClose={() => setPrompting(false)}
          onShowAnyway={() => {
            setPrompting(false);
            showToClient(true, () =>
              toast.success(pipelineWording.text("clientVisibleSwitch.visibleToTheWithoutConsentToast", {
                unitLower: vocabulary.unitLower,
              })),
            );
          }}
          onRecordConsent={() => {
            setPrompting(false);
            setRecording(true);
          }}
        />
      )}
      {recording && consents.on && (
        <PositionConsentPopup
          position={position}
          personId={personId}
          onSaved={() => void queryClient.invalidateQueries({ queryKey: pipelineApi.PIPELINE_KEY_PREFIX(projectId) })}
          onClose={() => setRecording(false)}
        />
      )}
    </div>
  );
}
