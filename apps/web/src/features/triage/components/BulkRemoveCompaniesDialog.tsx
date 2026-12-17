import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { companiesOf } from "../../sourcing/lib/sourcingSummary";
import { DECLINE_OFFERED } from "../lib/triageStages";
import { executivesOf } from "../lib/triageVocabulary";
import { companiesWording } from "../wording";

/** Asked before the ticked companies leave the mandate, naming everyone who goes with them; Remove waits for that count. */
export function BulkRemoveCompaniesDialog({
  open,
  companyCount,
  executiveCount,
  countFailed,
  removing,
  onCancel,
  onConfirm,
}: {
  open: boolean;
  companyCount: number;
  executiveCount?: number;
  /** The count could not be read, so nothing goes ahead unannounced. */
  countFailed: boolean;
  removing: boolean;
  onCancel: () => void;
  onConfirm: () => void;
}) {
  if (!open) return null;
  const companies = companiesOf(companyCount);

  return (
    <ConfirmDialog
      open
      title={`Remove ${companies}?`}
      confirmLabel="Remove from mandate"
      pending={removing}
      confirmDisabled={countFailed || executiveCount === undefined}
      onConfirm={onConfirm}
      onClose={onCancel}
    >
      <p>{companiesWording.text("bulkRemoveCompaniesDialog.thisRemovesFromThisMandate", { companies })}</p>
      {countFailed && (
        <p role="alert" className="text-u-offlimits">
          {companiesWording.text("bulkCompaniesDialog.couldNotCountExecutives")}
        </p>
      )}
      {!!executiveCount && (
        <p className="font-medium text-u-text">
          {companiesWording.text("bulkRemoveCompaniesDialog.everyoneMappedThereGoesToo", {
            executives: executivesOf(executiveCount),
          })}
        </p>
      )}
      <p>{companiesWording.text("bulkRemoveCompaniesDialog.theCompaniesThemselvesAreNot")}</p>
      <p className="text-u-text3">
        {DECLINE_OFFERED
          ? companiesWording.text("bulkRemoveCompaniesDialog.removingIsNotRememberedDecline")
          : companiesWording.text("bulkRemoveCompaniesDialog.removingIsNotRemembered")}
      </p>
    </ConfirmDialog>
  );
}
