import { Icon, ICONS } from "../../../components/layout/Icon";
import { cn } from "../../../lib/cn";
import { CAPTURE_STORE_URL } from "../lib/captureExtension";
import { useCaptureExtension } from "../lib/useCaptureExtension";
import { extensionWording } from "../wording";

/** The line under an empty Pipeline: where the people usually come from, while UNCAVA Capture is not installed. */
export function CaptureExtensionHint({ className }: { className?: string }) {
  if (useCaptureExtension() !== "notInstalled") return null;
  return (
    <p className={cn("flex flex-wrap items-center gap-x-1.5 gap-y-0.5", className)}>
      <Icon d={ICONS.puzzle} size={13} className="flex-none text-u-accent" />
      <span>{extensionWording.text("captureExtensionHint.pipelineEmpty")}</span>
      <a
        href={CAPTURE_STORE_URL}
        target="_blank"
        rel="noopener noreferrer"
        className="font-medium text-u-accent hover:underline"
      >
        Add to Chrome
      </a>
    </p>
  );
}
