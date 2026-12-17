import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Button, DateInput, Field, Input, Modal, useToast } from "../../../components/ui";
import { useRadioGroupKeys } from "../../../components/ui/useRadioGroupKeys";
import { ApiRequestError } from "../../../lib/apiClient";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import { useDebouncedValue } from "../../../lib/useComboboxList";
import { listPool } from "../../candidates/api/poolApi";
import { NO_POOL_FILTERS } from "../../candidates/lib/poolFilters";
import * as privacyRequestsApi from "../api/privacyRequestsApi";
import type { RequestedRight } from "../api/privacyRequestsApi";
import { RIGHT_LABEL } from "../lib/privacyRequests";
import { settingsWording } from "../wording";

const RIGHTS: readonly RequestedRight[] = ["copy", "deletion", "correction", "other"];
const REFERENCE_LIMIT = 40;
const MATCHES_SHOWN = 6;

/** The server's field names: `PersonDataRequests` shares the received date and reference with the export's request. */
const FIELD_OF: Readonly<Record<string, string>> = {
  personId: "personId",
  right: "right",
  receivedOn: "receivedOn",
  requestReceivedOn: "receivedOn",
  reference: "reference",
  requestReference: "reference",
};

interface ChosenPerson {
  personId: string;
  fullName: string;
}

function localToday(): string {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}-${String(now.getDate()).padStart(2, "0")}`;
}

/**
 * A request that came by email, phone or letter (`SettingsDataDialogs.dc.html`, `dataDialog=request-log`), due one
 * month after it arrived. A page request lists itself and never comes through here.
 */
export function LogPrivacyRequestModal({ today, onClose }: { today?: string; onClose: () => void }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const latest = today ?? localToday();
  const [search, setSearch] = useState("");
  const [person, setPerson] = useState<ChosenPerson | null>(null);
  const [right, setRight] = useState<RequestedRight | null>(null);
  const [receivedOn, setReceivedOn] = useState(latest);
  const [reference, setReference] = useState("");
  const [errors, setErrors] = useState<Record<string, string>>({});
  const chooseRight = (next: RequestedRight) => {
    setRight(next);
    setErrors(({ right: _cleared, ...rest }) => rest);
  };
  const keys = useRadioGroupKeys(RIGHTS, right, chooseRight);

  const query = useDebouncedValue(search.trim());
  const matches = useQuery({
    queryKey: ["privacy-request-person-search", query],
    queryFn: ({ signal }) => listPool({ ...NO_POOL_FILTERS, q: query }, 0, MATCHES_SHOWN, signal),
    enabled: person === null && query.length >= 2,
  });

  const log = useMutation({
    mutationFn: () =>
      privacyRequestsApi.logPrivacyRequest({
        personId: person!.personId,
        right: right!,
        receivedOn,
        reference: reference.trim() || null,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: privacyRequestsApi.PRIVACY_REQUESTS_KEY });
      toast(settingsWording.text("logPrivacyRequestModal.requestLoggedItIsDueToast"));
      onClose();
    },
    onError: (error) => {
      const fieldErrors = error instanceof ApiRequestError ? Object.entries(error.fieldErrors) : [];
      const shown = fieldErrors.filter(([field]) => FIELD_OF[field] !== undefined);
      if (shown.length > 0 && shown.length === fieldErrors.length) {
        setErrors(Object.fromEntries(shown.map(([field, message]) => [FIELD_OF[field], message])));
      } else toast.error(messageFor(error));
    },
  });

  const canLog = person !== null && right !== null && receivedOn !== "";

  return (
    <Modal
      open
      onClose={onClose}
      dismissible={!log.isPending}
      title="Log a request"
      subtitle={settingsWording.text("logPrivacyRequestModal.forARequestThatCame")}
      footer={
        <>
          <Button variant="secondary" disabled={log.isPending} onClick={onClose}>
            Cancel
          </Button>
          <Button disabled={!canLog} loading={log.isPending} onClick={() => log.mutate()}>
            Log request
          </Button>
        </>
      }
    >
      <Field label="Person" error={errors.personId}>
        {person ? (
          <div className="flex items-center gap-2.5 rounded-u-control border border-u-border bg-u-surface px-3 py-2">
            <span className="min-w-0 flex-1 truncate text-note font-medium text-u-text">{person.fullName}</span>
            <Button variant="ghost" size="xs" onClick={() => setPerson(null)}>
              Change
            </Button>
          </div>
        ) : (
          <Input
            value={search}
            placeholder="Search candidates"
            maxLength={200}
            onChange={(event) => setSearch(event.target.value)}
          />
        )}
      </Field>
      {person === null && query.length >= 2 && (
        <ul aria-label="Matching candidates" className="-mt-2 mb-4 rounded-u-control border border-u-border bg-u-surface">
          {matches.isError ? (
            <li className="px-3 py-2 text-note text-u-text3">{messageFor(matches.error)}</li>
          ) : matches.isSuccess && matches.data.people.length === 0 ? (
            <li className="px-3 py-2 text-note text-u-text3">
              {settingsWording.text("logPrivacyRequestModal.nobodyMatches")}
            </li>
          ) : (
            matches.data?.people.map((row) => (
              <li key={row.personId}>
                <button
                  type="button"
                  className="block w-full px-3 py-2 text-start hover:bg-u-raised"
                  onClick={() => {
                    setPerson({ personId: row.personId, fullName: row.fullName });
                    setErrors(({ personId: _cleared, ...rest }) => rest);
                  }}
                >
                  <span className="block text-note font-medium text-u-text">{row.fullName}</span>
                  {(row.title || row.companyName) && (
                    <span className="block truncate font-mono text-meta text-u-text3">
                      {[row.title, row.companyName].filter(Boolean).join(" · ")}
                    </span>
                  )}
                </button>
              </li>
            ))
          )}
        </ul>
      )}

      <div className="mb-4">
        <span className="mb-1.5 block type-micro-label font-mono text-u-text3">They asked for</span>
        <div
          ref={keys.ref}
          role="radiogroup"
          aria-label="They asked for"
          aria-invalid={errors.right ? true : undefined}
          onKeyDown={keys.onKeyDown}
          className="grid grid-cols-1 gap-2 sm:grid-cols-2"
        >
          {RIGHTS.map((option, index) => {
            const selected = option === right;
            return (
              <button
                key={option}
                type="button"
                role="radio"
                aria-checked={selected}
                tabIndex={(right === null ? index === 0 : selected) ? 0 : -1}
                onClick={() => chooseRight(option)}
                className={cn(
                  "rounded-u-card border px-3 py-2 text-start text-note font-medium text-u-text transition",
                  selected ? "border-u-accent bg-u-accent-tint" : "border-u-border bg-u-surface hover:border-u-text3",
                )}
              >
                {RIGHT_LABEL[option]}
              </button>
            );
          })}
        </div>
        {errors.right && (
          <p role="alert" className="mt-1.5 text-meta text-u-offlimits">
            {errors.right}
          </p>
        )}
      </div>

      <div className="grid grid-cols-1 gap-x-3 sm:grid-cols-2">
        <Field label="Received on" error={errors.receivedOn}>
          <DateInput value={receivedOn} max={latest} onChange={setReceivedOn} />
        </Field>
        <Field label="Your reference" error={errors.reference}>
          <Input
            value={reference}
            invalid={errors.reference !== undefined}
            maxLength={REFERENCE_LIMIT}
            placeholder="Optional, e.g. DSR-15"
            onChange={(event) => {
              setReference(event.target.value);
              setErrors(({ reference: _cleared, ...rest }) => rest);
            }}
          />
        </Field>
      </div>
      <p className="-mt-2 font-mono text-meta text-u-text3">
        {settingsWording.text("logPrivacyRequestModal.useYourOwnCodeNever")}
      </p>
    </Modal>
  );
}
