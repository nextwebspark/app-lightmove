import { Fragment, useSyncExternalStore, type ReactNode } from "react";
import { languageRevision, subscribeLanguage } from "./languageStore";

/** Screens read their text as they draw, so a change of language draws them all again, as a change of zone does. */
export function LanguageBoundary({ children }: { children: ReactNode }) {
  const revision = useSyncExternalStore(subscribeLanguage, languageRevision, languageRevision);
  return <Fragment key={revision}>{children}</Fragment>;
}
