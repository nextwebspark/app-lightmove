import { useEffect } from "react";
import { startWordingRefresh } from "./wordingStore";

export function WordingRefresh() {
  useEffect(() => startWordingRefresh(), []);
  return null;
}
