import { useId, useState } from "react";
import { ConsentMark } from "../../candidates/components/consent/ConsentMark";
import type { CardConsentLines } from "../lib/positionConsent";

/**
 * A card's consent (`PositionPipeline.dc.html`): one mark and no words. Hover or focus draws the tooltip over the
 * card's foot, which must be the positioned box; a click opens the consent popup.
 */
export function PipelineConsentMark({ lines, onOpen }: { lines: CardConsentLines; onOpen: () => void }) {
  const [isTipOpen, setTipOpen] = useState(false);
  const tipId = useId();
  return (
    <>
      <button
        type="button"
        aria-haspopup="dialog"
        aria-label={lines.aria}
        aria-describedby={isTipOpen ? tipId : undefined}
        onClick={(event) => {
          event.stopPropagation();
          setTipOpen(false);
          onOpen();
        }}
        onMouseEnter={() => setTipOpen(true)}
        onMouseLeave={() => setTipOpen(false)}
        onFocus={() => setTipOpen(true)}
        onBlur={() => setTipOpen(false)}
        className="grid size-[22px] flex-none cursor-pointer place-items-center rounded-u-control hover:bg-u-border"
      >
        <ConsentMark kind={lines.kind} size={10} />
      </button>
      {isTipOpen && (
        <span
          id={tipId}
          role="tooltip"
          className="pointer-events-none absolute -inset-x-1 bottom-[calc(100%+6px)] z-[6] flex flex-col gap-[3px] rounded-u-chip border border-u-border bg-u-surface px-3 py-2 shadow-u-e3"
        >
          <span className="flex items-center gap-1.5 text-note font-semibold text-u-text">
            <ConsentMark kind={lines.kind} size={10} />
            {lines.label}
          </span>
          <span className="text-note text-u-text2">{lines.how}</span>
          {lines.when && <span className="text-note text-u-text2">{lines.when}</span>}
          <span className="mt-[3px] font-mono text-meta text-u-text3">{lines.cta}</span>
        </span>
      )}
    </>
  );
}
