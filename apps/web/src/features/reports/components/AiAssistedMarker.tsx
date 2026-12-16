import { useId } from "react";

const AI_ASSISTED_EXPLAINED =
  "Parts of the research behind this report were drafted with AI and confirmed by our consultants.";

/**
 * The report footer's AI-assisted line (#1469). The mockup explains it on hover; keyboard and screen-reader users
 * reach the same sentence by focus and as the marker's description.
 */
export function AiAssistedMarker() {
  const descriptionId = useId();
  return (
    <>
      <span
        tabIndex={0}
        title={AI_ASSISTED_EXPLAINED}
        aria-describedby={descriptionId}
        className="cursor-help rounded-sm underline decoration-dotted underline-offset-2 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-u-accent"
      >
        AI-assisted
      </span>
      <span id={descriptionId} className="sr-only">
        {AI_ASSISTED_EXPLAINED}
      </span>
    </>
  );
}
