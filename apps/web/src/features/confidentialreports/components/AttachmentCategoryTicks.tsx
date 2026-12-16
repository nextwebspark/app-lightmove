import { CheckBox } from "../../../components/ui/FilterCheckRow";
import type { PersonDocumentCategory } from "../../candidates/api/types";
import { DOCUMENT_CATEGORIES } from "../../candidates/lib/documents";
import { NEVER_ATTACHED } from "../lib/reportAttachments";

/** A report is never attached to another, nor a consent's proof, so neither category is one to tick. */
const ATTACHABLE_CATEGORIES = DOCUMENT_CATEGORIES.filter((category) => !NEVER_ATTACHED.has(category.value));

/** The document categories ticked on every new report: they follow the report, untouched, at the end of its PDF. */
export function AttachmentCategoryTicks({
  label,
  ticked,
  disabled = false,
  onChange,
}: {
  label: string;
  ticked: readonly PersonDocumentCategory[];
  disabled?: boolean;
  onChange: (ticked: PersonDocumentCategory[]) => void;
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-x-[18px] gap-y-2">
      {ATTACHABLE_CATEGORIES.map((category) => {
        const on = ticked.includes(category.value);
        return (
          <button
            key={category.value}
            type="button"
            role="checkbox"
            aria-checked={on}
            disabled={disabled}
            onClick={() =>
              onChange(on ? ticked.filter((each) => each !== category.value) : [...ticked, category.value])
            }
            className="inline-flex items-center gap-2 py-0.5 text-body text-u-text"
          >
            <CheckBox checked={on} />
            {category.label}
          </button>
        );
      })}
    </div>
  );
}
