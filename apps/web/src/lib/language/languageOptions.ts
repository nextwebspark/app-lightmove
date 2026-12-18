import type { ListboxOption } from "../../components/ui/ListboxSelect";
import type { ShownLanguage } from "./useShownLanguages";

/** The shown languages as a picker lists them, each in its own name, a Beta one tagged. */
export function languageSelectOptions(shown: readonly ShownLanguage[]): ListboxOption<string>[] {
  return shown.map((language) => ({
    value: language.code,
    label: language.name,
    badge: language.status === "BETA" ? "Beta" : undefined,
  }));
}
