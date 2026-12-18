import { useQuery } from "@tanstack/react-query";
import { request } from "../apiClient";

/** How far a language has come: a hidden one is shown only where the deployment asks (dev, e2e). */
export type LanguageStatus = "HIDDEN" | "BETA" | "OFFERED";

/** A language a person may pick here (`GET /languages`): its code, its own name and its status. */
export interface ShownLanguage {
  code: string;
  name: string;
  status: LanguageStatus;
}

interface LanguagesResponse {
  languages: ShownLanguage[];
}

const LANGUAGES_KEY = ["languages"] as const;
const ENGLISH_ONLY: ShownLanguage[] = [{ code: "en", name: "English", status: "OFFERED" }];

/** The languages shown in this deployment, English first; English alone until the list arrives. */
export function useShownLanguages(): ShownLanguage[] {
  const languages = useQuery({
    queryKey: LANGUAGES_KEY,
    queryFn: () => request<LanguagesResponse>("/languages"),
    staleTime: Infinity,
  });
  return languages.data?.languages ?? ENGLISH_ONLY;
}
