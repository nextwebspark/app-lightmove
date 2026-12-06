import { useMemo, useSyncExternalStore } from "react";
import type { WordingModule, WordingValues } from "./wording";
import { subscribeWording, wordingRevision } from "./wordingStore";

export type WordingTexts<E extends string> = Readonly<Record<E, (values?: WordingValues) => string>>;

/** Unlike `module.text()`, draws again the moment a published edit arrives: for the Wording console itself. */
export function useWording<E extends string, K extends E>(module: WordingModule<E>, entries: readonly K[]): WordingTexts<K> {
  const revision = useSyncExternalStore(subscribeWording, wordingRevision, wordingRevision);
  return useMemo(
    () => Object.fromEntries(entries.map((entry) => [entry, (values?: WordingValues) => module.text(entry, values)])) as Record<
      K,
      (values?: WordingValues) => string
    >,
    // The revision is what changes the answer: the functions read the store when called.
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [module, revision],
  );
}
