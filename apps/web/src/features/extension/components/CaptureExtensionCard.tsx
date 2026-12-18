import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button } from "../../../components/ui";
import {
  openCaptureConnectPage,
  openCaptureStoreListing,
  useCaptureExtension,
  useCapturePromptSnooze,
} from "../lib/useCaptureExtension";
import { extensionWording } from "../wording";

/** Home's offer of UNCAVA Capture, while it is missing or not connected (`ExtensionInstall.dc.html`). */
export function CaptureExtensionCard() {
  const status = useCaptureExtension();
  const { isSnoozed, snooze } = useCapturePromptSnooze();
  if (isSnoozed || (status !== "notInstalled" && status !== "notConnected")) return null;

  const isInstalled = status === "notConnected";
  return (
    <section
      aria-label="UNCAVA Capture"
      className="mb-4 flex flex-wrap items-center gap-x-4 gap-y-3 rounded-u-card border border-u-border-strong bg-u-surface px-4 py-3.5"
    >
      <span aria-hidden="true" className="grid size-10 flex-none place-items-center rounded-u-card bg-u-accent-tint text-u-accent">
        <Icon d={ICONS.puzzle} size={18} />
      </span>
      <div className="min-w-[240px] flex-1">
        <h2 className="text-body font-semibold text-u-text">
          {isInstalled ? "Connect UNCAVA Capture" : extensionWording.text("captureExtensionCard.installTitle")}
        </h2>
        <p className="mt-0.5 text-note text-u-text3">
          {extensionWording.text(isInstalled ? "captureExtensionCard.connectBody" : "captureExtensionCard.installBody")}
        </p>
      </div>
      <div className="flex items-center gap-2">
        <Button size="sm" onClick={isInstalled ? openCaptureConnectPage : openCaptureStoreListing}>
          {isInstalled ? "Connect" : "Add to Chrome"}
          {!isInstalled && <Icon d={ICONS.externalLink} size={12} />}
        </Button>
        <Button size="sm" variant="ghost" onClick={snooze}>
          Not now
        </Button>
      </div>
    </section>
  );
}
