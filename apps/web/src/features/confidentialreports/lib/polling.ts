import { isFailedTrip } from "../../../lib/apiClient";

const LONGEST_WAIT_MS = 30_000;

interface PolledState<T> {
  state: { status: string; data: T | undefined; error: unknown; dataUpdatedAt: number; errorUpdatedAt: number };
}

/**
 * A `refetchInterval` asking again every `everyMs` while `waiting` holds. A refusal (the report or template gone, the
 * seat lost) stops it; a failed trip only skips a beat, or one dropped request would leave a spinner up for good. Each
 * failed trip waits as long again as it has been failing, up to 30 s, so a struggling server, or a bug that fails
 * every read, is not asked every 2 s.
 */
export function pollingWhile<T>(waiting: (data: T | undefined) => boolean, everyMs: number) {
  return ({ state }: PolledState<T>): number | false => {
    if (!waiting(state.data)) return false;
    if (state.status !== "error") return everyMs;
    if (!isFailedTrip(state.error)) return false;
    return Math.min(Math.max(everyMs, state.errorUpdatedAt - state.dataUpdatedAt), LONGEST_WAIT_MS);
  };
}

/** What a screen still holding data should say went wrong: a refusal, never a failed trip it is asking again. */
export function failureToShow(query: { data: unknown; error: unknown }): unknown {
  return query.data !== undefined && isFailedTrip(query.error) ? null : query.error;
}
