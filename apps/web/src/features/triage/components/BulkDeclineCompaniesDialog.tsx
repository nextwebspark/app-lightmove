import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { companiesOf } from "../../sourcing/lib/sourcingSummary";
import { executivesOf } from "../lib/triageVocabulary";
import { companiesWording } from "../wording";

/** Asked before the ticked companies are declined: everyone at them goes too, and comes back with them. */
export function BulkDeclineCompaniesDialog({
  open,
  companyCount,
  executiveCount,
  declining,
  onCancel,
  onConfirm,
}: {
  open: boolean;
  companyCount: number;
  /** Everyone mapped across them; undefined until read. */
  executiveCount?: number;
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
      confirmDisabled={executiveCount === undefined}
      onConfirm={onConfirm}
      onClose={onCancel}
    >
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
