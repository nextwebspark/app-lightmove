import { isFailedTrip } from "../../../lib/apiClient";

interface PolledState<T> {
  state: { status: string; data: T | undefined; error: unknown };
}

/**
 * A `refetchInterval` asking again every `everyMs` while `waiting` holds. A refusal (the report or template gone, the
 * seat lost) stops it; a failed trip only skips a beat, or one dropped request would leave a spinner up for good.
 */
export function pollingWhile<T>(waiting: (data: T | undefined) => boolean, everyMs: number) {
  return (query: PolledState<T>): number | false => {
    if (!waiting(query.state.data)) return false;
    return query.state.status === "error" && !isFailedTrip(query.state.error) ? false : everyMs;
  };
}

/** What a screen still holding data should say went wrong: a refusal, never a failed trip it is asking again. */
export function failureToShow(query: { data: unknown; error: unknown }): unknown {
  return query.data !== undefined && isFailedTrip(query.error) ? null : query.error;
}
