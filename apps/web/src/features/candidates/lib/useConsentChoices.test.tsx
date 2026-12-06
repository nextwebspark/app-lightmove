import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import * as documentsApi from "../api/documentsApi";
import { PERSON_NOTES_KEY, PERSON_TIMELINE_KEY } from "../api/personCrmApi";
import * as poolApi from "../api/poolApi";
import * as positionConsentApi from "../api/positionConsentApi";
import type { PersonRecord, RecordConsentChoicePayload } from "../api/types";
import { usePositionConsents, useRecordConsentChoice } from "./useConsentChoices";

const dataProtection = vi.hoisted(() => ({ offered: true }));

vi.mock("./useDataProtection", () => ({
  useDataProtection: () => ({ offered: dataProtection.offered, isPending: false, candidateNoticeUrl: null }),
}));

vi.mock("../api/poolApi", async (importOriginal) => ({
  ...(await importOriginal<typeof poolApi>()),
  recordConsentChoice: vi.fn(),
}));

vi.mock("../api/positionConsentApi", async (importOriginal) => ({
  ...(await importOriginal<typeof positionConsentApi>()),
  getPositionConsents: vi.fn(),
}));

const PERSON = "person-1";

function clientWith(...keys: (readonly unknown[])[]): QueryClient {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  for (const key of keys) client.setQueryData(key, "held");
  return client;
}

const wrapperOf =
  (client: QueryClient) =>
  ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;

beforeEach(() => {
  dataProtection.offered = true;
  vi.mocked(poolApi.recordConsentChoice).mockReset();
  vi.mocked(positionConsentApi.getPositionConsents).mockReset();
});

describe("recording a consent choice", () => {
  it("sends the choice with its proof, and refreshes the person, the positions' consents, notes and documents", async () => {
    const record = { personId: PERSON, fullName: "Fatima Al Mansoori" } as PersonRecord;
    vi.mocked(poolApi.recordConsentChoice).mockResolvedValue(record);
    const stale = [
      poolApi.POOL_NOTES_KEY(PERSON),
      [...poolApi.POOL_KEY, "timeline", PERSON],
      positionConsentApi.POSITION_CONSENTS_KEY("p1"),
      PERSON_NOTES_KEY("p1", "c1"),
      PERSON_TIMELINE_KEY("p1", "c1"),
      documentsApi.DOCUMENTS_KEY({ kind: "person", personId: PERSON }),
      documentsApi.DOCUMENTS_KEY({ kind: "position", projectId: "p1", candidateId: "c1" }),
    ];
    const untouched = ["candidates", "p1", "rows"] as const;
    const client = clientWith(...stale, untouched);
    const { result } = renderHook(() => useRecordConsentChoice(PERSON), { wrapper: wrapperOf(client) });
    const body: RecordConsentChoicePayload = {
      choice: "this_role",
      projectIds: ["p1"],
      note: { kind: "call", body: "Agreed to be considered for the CFO role.", occurredAt: "2026-12-05T10:30:00Z" },
      documentIds: ["d1"],
      emailCopy: true,
    };

    await act(async () => {
      await result.current.mutateAsync(body);
    });

    expect(poolApi.recordConsentChoice).toHaveBeenCalledWith(PERSON, body);
    expect(client.getQueryData(poolApi.PERSON_RECORD_KEY(PERSON))).toBe(record);
    for (const key of stale) expect(client.getQueryState(key)?.isInvalidated).toBe(true);
    expect(client.getQueryState(untouched)?.isInvalidated).toBe(false);
  });
});

describe("a position's consents", () => {
  it("reads every candidate's standing on the position", async () => {
    vi.mocked(positionConsentApi.getPositionConsents).mockResolvedValue({
      trackConsent: true,
      rows: [
        {
          candidateId: "c1",
          personId: PERSON,
          standing: "this_role",
          answeredAt: "2026-12-05T10:30:00Z",
          channel: "phone",
          endsAt: null,
          noteId: "n1",
        },
      ],
    });
    const { result } = renderHook(() => usePositionConsents("p1"), { wrapper: wrapperOf(clientWith()) });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data?.rows[0].standing).toBe("this_role");
    expect(vi.mocked(positionConsentApi.getPositionConsents).mock.calls[0][0]).toBe("p1");
  });

  it("asks nothing where data protection is not offered, since the route is not there", async () => {
    dataProtection.offered = false;
    const { result } = renderHook(() => usePositionConsents("p1"), { wrapper: wrapperOf(clientWith()) });

    await waitFor(() => expect(result.current.fetchStatus).toBe("idle"));
    expect(positionConsentApi.getPositionConsents).not.toHaveBeenCalled();
  });
});
