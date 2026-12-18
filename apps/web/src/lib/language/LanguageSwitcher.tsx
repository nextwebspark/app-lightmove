import { useMemo } from "react";
import { Icon, ICONS } from "../../components/layout/Icon";
import { ListboxSelect } from "../../components/ui/ListboxSelect";
import { cn } from "../cn";
import { languageSelectOptions } from "./languageOptions";
import { applyLanguage, currentLanguage } from "./languageStore";
import { PSEUDO } from "./languages";
import { useShownLanguages } from "./useShownLanguages";

/**
 * The quiet language choice of a page read before sign-in; once someone signs in, their account's language wins. A
 * language this page reads in that is no longer shown stays listed, so a reader can always leave it.
 */
export function LanguageSwitcher({ className }: { className?: string }) {
  const shown = useShownLanguages();
  const current = currentLanguage();
  const options = useMemo(() => {
    const listed = languageSelectOptions(shown);
    const stranded = current !== PSEUDO && !shown.some((language) => language.code === current.code);
    return stranded ? [{ value: current.code, label: current.ownName }, ...listed] : listed;
  }, [shown, current]);
  if (options.length < 2) return null;
  const held = options.find((option) => option.value === current.code) ?? options[0];

  return (
    <ListboxSelect
      aria-label={`Language: ${held.label}`}
      value={held.value}
      options={options}
      onChange={(code) => applyLanguage(code, { now: true })}
      width={220}
      leading={<Icon d={ICONS.globe} size={13} className="flex-none text-u-text3" />}
      className={cn(
        "h-7 w-auto gap-1.5 border-u-border bg-transparent px-2.5 py-0 text-note font-medium text-u-text3 hover:text-u-text",
        className,
      )}
    />
  );
}
