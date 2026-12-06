import { useState } from "react";
import { Button, Modal } from "../../../components/ui";
import { usePipelineCatalog } from "../../workspace/lib/usePipelineCatalog";
import type { Candidate } from "../api/types";
import { statusLabelOf } from "../lib/pipelineStatus";
import { candidatesWording } from "../wording";

/**
 * Confirms removing an executive from the mandate: only this mandate's row goes, the Research way out is offered
 * as the alternative, and when they are alone at their company an unticked box offers to remove the company too.
 */
export function RemoveCandidateDialog({
  candidate,
  soleAtCompany = false,
  removing,
  onCancel,
  onConfirm,
}: {
  /** The executive awaiting confirmation, or null when the dialog is closed. */
  candidate: Candidate | null;
  /** They are under a company and nobody else is mapped there, on any stage. */
  soleAtCompany?: boolean;
  removing: boolean;
  onCancel: () => void;
  onConfirm: (candidate: Candidate, options: { withCompany: boolean }) => void;
}) {
  if (!candidate) return null;

  return (
    <RemoveCandidateConfirmation
      key={candidate.id}
      candidate={candidate}
      offersCompany={soleAtCompany && !!candidate.triageCompanyId && !!candidate.companyName}
      removing={removing}
      onCancel={onCancel}
      onConfirm={onConfirm}
    />
  );
}

function RemoveCandidateConfirmation({
  candidate,
  offersCompany,
  removing,
  onCancel,
  onConfirm,
}: {
  candidate: Candidate;
  offersCompany: boolean;
  removing: boolean;
  onCancel: () => void;
  onConfirm: (candidate: Candidate, options: { withCompany: boolean }) => void;
}) {
  const [withCompany, setWithCompany] = useState(false);
  const { catalog } = usePipelineCatalog();
  const outOfScopeLabel = statusLabelOf("outOfScope", catalog);

  return (
    <Modal open onClose={onCancel} title={`Remove ${candidate.fullName}?`}>
      <p className="text-[13px]/[1.6] text-u-text2">
        {candidatesWording.text("removeCandidateDialog.thisRemovesThisMandatesResearch", {
          fullName: candidate.fullName ?? "",
        })}
      </p>
      <p className="mt-2.5 text-[13px]/[1.6] text-u-text3">
        {candidatesWording.text("removeCandidateDialog.ifTheyAreSimplyNot", {
          outOfScopeLabel: outOfScopeLabel ?? "",
        })}
      </p>
      {offersCompany && (
        <label className="mt-4 flex items-start gap-2.5 text-body text-u-text2">
          <input
            type="checkbox"
            checked={withCompany}
            onChange={(event) => setWithCompany(event.target.checked)}
            className="mt-[3px] size-3.5 flex-none accent-u-accent"
          />
          <span>
            Also remove {candidate.companyName} — no one else is at it
          </span>
        </label>
      )}

      <div className="mt-5 flex justify-end gap-2">
        <Button variant="secondary" onClick={onCancel} disabled={removing}>
          Cancel
        </Button>
        <Button
          variant="primary"
          loading={removing}
          onClick={() => onConfirm(candidate, { withCompany: offersCompany && withCompany })}
        >
          Remove from mandate
        </Button>
      </div>
    </Modal>
  );
}
