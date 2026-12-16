import { formatInstantDateTime } from "../../../lib/datetime";
import type { LastCall } from "../api/types";
import { shortWhen } from "./candidateActivity";
import { outcomeLabel } from "./noteOutcomes";
import { candidatesWording } from "../wording";

/** "Last call 14 Sep · No answer · Sara Al-Mansour": when, how it went and who logged it. An older year names itself. */
export function lastCallLine(call: LastCall, now: Date = new Date()): string {
  const outcome = call.outcome ? outcomeLabel(call.outcome) : null;
  return [`Last call ${shortWhen(call.at, now)}`, outcome, call.byName ?? "A former member"]
    .filter(Boolean)
    .join(" · ");
}

export function lastCallTitle(call: LastCall): string {
  const when = formatInstantDateTime(call.at);
  const what = candidatesWording.text("lastCall.theNewestCallAnyoneOn");
  return when ? `${when} · ${what}` : what;
}
