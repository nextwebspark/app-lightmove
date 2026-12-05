import type { DraftEvidence } from "../api/types";

/** Where this came from: the passages a drafted value rests on, folded until asked for. */
export function ValueEvidence({
  id,
  items,
  open,
  onToggle,
}: {
  id: string;
  items: DraftEvidence[];
  open: boolean;
  onToggle: () => void;
}) {
  const listId = `cr-evidence-${id}`;
  return (
    <>
      <button
        type="button"
        onClick={onToggle}
        aria-expanded={open}
        aria-controls={listId}
        className="mt-1.5 font-mono text-meta font-medium text-u-text3 hover:text-u-text"
      >
        {open ? "Hide where this came from" : "Where this came from"}
      </button>
      {open && (
        <ul id={listId} className="mt-1.5 grid gap-1.5">
          {items.map((item, index) => (
            <li key={index} className="border-s-2 border-u-border-strong py-0.5 ps-2.5">
              <span className="block font-mono text-eyebrow font-semibold text-u-text3">{item.from}</span>
              {item.quote && <span className="mt-0.5 block text-meta text-u-text2">“{item.quote}”</span>}
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
