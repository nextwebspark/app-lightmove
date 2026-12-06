import { useEffect } from "react";
import { startWordingRefresh } from "./wordingStore";

/** Keeps the published wording edits current while the app is open. Draws nothing. */
export function WordingRefresh() {
  useEffect(() => startWordingRefresh(), []);
  return null;
}
