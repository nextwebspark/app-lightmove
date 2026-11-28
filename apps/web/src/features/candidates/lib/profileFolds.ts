import type { CandidateCompensation } from "../api/types";
import { expectedPackageOf, formatAmount, joinedFacts, mobilityOf } from "./compensation";

/**
 * The Compensation fold's folded line: the base and the notice period, the two a consultant asks first — else what a
 * move would take, so a record holding only that never folds to "Nothing on file".
 */
export function compensationFoldSummary(compensation: CandidateCompensation): string | null {
  const currency = compensation.currency ?? "";
  const asked = joinedFacts([
    formatAmount(currency, compensation.baseSalary),
    compensation.noticePeriod ? `Notice: ${compensation.noticePeriod.toLowerCase()}` : null,
  ]);
  const expectations = compensation.expectations;
  if (asked !== null || !expectations) return asked;
  const expected = expectedPackageOf(currency, expectations);
  return joinedFacts([
    expected === null ? null : `Expected: ${expected}`,
    expectations.availableFrom === null ? null : `Available from ${expectations.availableFrom}`,
    mobilityOf(expectations),
  ]);
}

const FOLD_FIND_ATTEMPTS = 20;
const FOLD_FIND_INTERVAL_MS = 50;

/** Scrolls a fold into view once it is drawn — it may be on a tab that is only now being shown. */
export function scrollToFold(foldId: string): () => void {
  let attempts = 0;
  let timer: number | undefined;
  const find = () => {
    const target = document.getElementById(`${foldId}-section-body`)?.closest("section");
    if (target) target.scrollIntoView?.({ block: "start", behavior: "smooth" });
    else if (++attempts < FOLD_FIND_ATTEMPTS) timer = window.setTimeout(find, FOLD_FIND_INTERVAL_MS);
  };
  timer = window.setTimeout(find, 0);
  return () => window.clearTimeout(timer);
}
