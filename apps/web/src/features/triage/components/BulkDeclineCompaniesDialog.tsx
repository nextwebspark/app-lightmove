import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { companiesOf } from "../../sourcing/lib/sourcingSummary";
import { executivesOf } from "../lib/triageVocabulary";
import { companiesWording } from "../wording";

/** Asked before the ticked companies are declined: everyone at them goes too, and comes back with them. */
export function BulkDeclineCompaniesDialog({
  open,
  companyCount,
  executiveCount,
  countFailed,
  declining,
  onCancel,
  onConfirm,
}: {
  open: boolean;
  companyCount: number;
  executiveCount?: number;
  /** The count could not be read, so nothing goes ahead unannounced. */
  countFailed: boolean;
  declining: boolean;
  onCancel: () => void;
  onConfirm: () => void;
}) {
  if (!open) return null;
  const companies = companiesOf(companyCount);

  return (
    <ConfirmDialog
      open
      title={`Decline ${companies}?`}
      confirmLabel={companyCount === 1 ? "Decline company" : "Decline companies"}
      pending={declining}
      confirmDisabled={countFailed || executiveCount === undefined}
      onConfirm={onConfirm}
      onClose={onCancel}
    >
      {countFailed && (
        <p role="alert" className="text-u-offlimits">
          {companiesWording.text("bulkCompaniesDialog.couldNotCountExecutives")}
        </p>
      )}
      {!!executiveCount && (
        <p className="font-medium text-u-text">
          {companiesWording.text("bulkDeclineCompaniesDialog.everyoneMappedThereIsDeclined", {
            executives: executivesOf(executiveCount),
          })}
        </p>
      )}
      <p>{companiesWording.text("bulkDeclineCompaniesDialog.backToUniverseBringsThem")}</p>
    </ConfirmDialog>
  );
}
