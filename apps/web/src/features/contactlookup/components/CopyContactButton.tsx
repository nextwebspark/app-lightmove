import { Icon, ICONS } from "../../../components/layout/Icon";
import { useToast } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import { copyText } from "../../../lib/clipboard";
import { contactLookupWording } from "../wording";

export function CopyContactButton({
  what,
  value,
  size = 13,
  className,
  onPress,
}: {
  what: "Email" | "Phone";
  value: string;
  size?: number;
  className?: string;
  /** Takes the press and the copy itself, to run it now or once a caution is read. */
  onPress?: (copy: () => void) => void;
}) {
  const toast = useToast();
  const copy = async () => {
    if (!(await copyText(value))) toast(contactLookupWording.text("copyContactButton.couldntCopyToast"));
    else if (what === "Email") toast(contactLookupWording.text("copyContactButton.emailCopiedToast"));
    else toast(contactLookupWording.text("copyContactButton.phoneCopiedToast"));
  };
  return (
    <button
      type="button"
      onClick={() => (onPress ? onPress(() => void copy()) : void copy())}
      aria-label={`Copy ${what.toLowerCase()}`}
      title="Copy"
      className={cn(
        "flex flex-none rounded-md p-1 text-u-text3 transition hover:bg-u-raised hover:text-u-text",
        className,
      )}
    >
      <Icon d={ICONS.copy} size={size} />
    </button>
  );
}
