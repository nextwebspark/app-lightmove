import { useLayoutEffect, useRef, type ReactNode } from "react";
import { useLocation } from "react-router-dom";
import { languagePage, languageReloadPending } from "./languageStore";

/**
 * A language that arrived with a sign-in takes effect at the next navigation, by loading the page afresh in it. The
 * destination is never drawn in the old language first, so nothing it does on arriving runs twice.
 */
export function LanguageBoundary({ children }: { children: ReactNode }) {
  const { key } = useLocation();
  const drawnKey = useRef(key);
  const leaving = key !== drawnKey.current && languageReloadPending();
  useLayoutEffect(() => {
    if (leaving) languagePage.reload();
    else drawnKey.current = key;
  });
  return leaving ? null : children;
}
