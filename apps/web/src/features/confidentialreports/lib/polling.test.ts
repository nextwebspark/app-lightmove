import { describe, expect, it } from "vitest";
import { ApiRequestError } from "../../../lib/apiClient";
import { failureToShow, pollingWhile } from "./polling";

const EVERY_MS = 2000;
const poll = pollingWhile<{ busy: boolean }>((data) => data?.busy ?? false, EVERY_MS);

function failure(status: number) {
  return new ApiRequestError({ code: status >= 500 ? "INTERNAL_ERROR" : "NOT_FOUND", detail: "x", status, correlationId: "none" });
}

function state(overrides: Partial<{ status: string; error: unknown; dataUpdatedAt: number; errorUpdatedAt: number }>) {
  return {
    state: { status: "success", data: { busy: true }, error: null, dataUpdatedAt: 1_000, errorUpdatedAt: 0, ...overrides },
  };
}

describe("pollingWhile", () => {
  it("asks every beat while waiting, and stops once nothing is", () => {
    expect(poll(state({}))).toBe(EVERY_MS);
    expect(poll({ state: { ...state({}).state, data: { busy: false } } })).toBe(false);
  });

  it("stops on a refusal", () => {
    expect(poll(state({ status: "error", error: failure(404), errorUpdatedAt: 3_000 }))).toBe(false);
  });

  it("waits as long again as a failed trip has been failing, up to 30 s", () => {
    expect(poll(state({ status: "error", error: failure(503), errorUpdatedAt: 2_500 }))).toBe(EVERY_MS);
    expect(poll(state({ status: "error", error: new TypeError("Failed to fetch"), errorUpdatedAt: 9_000 }))).toBe(8_000);
    expect(poll(state({ status: "error", error: failure(503), errorUpdatedAt: 120_000 }))).toBe(30_000);
  });
});

describe("failureToShow", () => {
  it("hides a failed trip from a screen still holding data, never a refusal", () => {
    expect(failureToShow({ data: {}, error: failure(503) })).toBeNull();
    expect(failureToShow({ data: {}, error: failure(404) })).toEqual(failure(404));
    expect(failureToShow({ data: undefined, error: failure(503) })).toEqual(failure(503));
  });
});
