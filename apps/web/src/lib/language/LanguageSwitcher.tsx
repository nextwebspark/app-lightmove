import { useMemo, useSyncExternalStore } from "react";
import { Icon, ICONS } from "../../components/layout/Icon";
import { ListboxSelect } from "../../components/ui/ListboxSelect";
import { cn } from "../cn";
import { languageSelectOptions } from "./languageOptions";
import { applyLanguage, currentLanguage, subscribeLanguage } from "./languageStore";
import { useShownLanguages } from "./useShownLanguages";

/**
 * The quiet language choice of a page read before sign-in. It remembers the choice in this browser; once someone signs
 * in, their account's language wins. Nothing to choose, nothing drawn.
 */
export function LanguageSwitcher({ className }: { className?: string }) {
  const shown = useShownLanguages();
  const current = useSyncExternalStore(subscribeLanguage, currentLanguage, currentLanguage);
  const options = useMemo(() => languageSelectOptions(shown), [shown]);
  if (shown.length < 2) return null;
  const held = shown.find((language) => language.code === current.code) ?? shown[0];

  return (
    <ListboxSelect
      aria-label={`Language: ${held.name}`}
      value={held.code}
      options={options}
      onChange={(code) => void applyLanguage(code, { now: true })}
      width={220}
      leading={<Icon d={ICONS.globe} size={13} className="flex-none text-u-text3" />}
      className={cn(
        "w-auto gap-1.5 border-transparent bg-transparent px-2 py-1 text-meta text-u-text3 hover:border-u-border",
        className,
      )}
    />
  );
}
