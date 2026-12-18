/** How far a language has come: a hidden one is shown only where the deployment asks (dev, tests, e2e). */
export type LanguageStatus = "HIDDEN" | "BETA" | "OFFERED";

/** A language Uncava's text exists in: the server's `Language`, mirrored (`languages.test.ts` holds the two together). */
export interface LanguageSpec {
  code: string;
  ownName: string;
  /** The region whose dates, numbers and plural rules the language's text follows. */
  formatLocale: string;
  status: LanguageStatus;
}

export const LANGUAGES: readonly LanguageSpec[] = [
  { code: "en", ownName: "English", formatLocale: "en-GB", status: "OFFERED" },
  { code: "de", ownName: "Deutsch", formatLocale: "de-DE", status: "HIDDEN" },
  { code: "fr", ownName: "Français", formatLocale: "fr-FR", status: "HIDDEN" },
  { code: "es", ownName: "Español", formatLocale: "es-ES", status: "HIDDEN" },
  { code: "it", ownName: "Italiano", formatLocale: "it-IT", status: "HIDDEN" },
  { code: "nl", ownName: "Nederlands", formatLocale: "nl-NL", status: "HIDDEN" },
  { code: "pl", ownName: "Polski", formatLocale: "pl-PL", status: "HIDDEN" },
  { code: "pt", ownName: "Português", formatLocale: "pt-PT", status: "HIDDEN" },
];

export const ENGLISH: LanguageSpec = LANGUAGES[0];

/** English, accented and a third longer, so missed text and clipped layouts show at a glance. Never stored. */
export const PSEUDO: LanguageSpec = { code: "pseudo", ownName: "Pseudo", formatLocale: "en-GB", status: "HIDDEN" };

export function languageOf(code: string | null | undefined): LanguageSpec | undefined {
  if (code === PSEUDO.code) return PSEUDO;
  return LANGUAGES.find((language) => language.code === code);
}
