import { Fragment, useLayoutEffect, useSyncExternalStore, type ReactNode } from "react";
import { useLocation } from "react-router-dom";
import { languageRevision, showPendingLanguage, subscribeLanguage } from "./languageStore";

/**
 * Screens read their text as they draw, so a change of language draws them all again, as a change of zone does. A
 * language that arrives with a sign-in waits for the next navigation, when the page that signed in is leaving anyway.
 */
export function LanguageBoundary({ children }: { children: ReactNode }) {
  const { key } = useLocation();
  const revision = useSyncExternalStore(subscribeLanguage, languageRevision, languageRevision);
  useLayoutEffect(() => showPendingLanguage(), [key]);
  return <Fragment key={revision}>{children}</Fragment>;
}
