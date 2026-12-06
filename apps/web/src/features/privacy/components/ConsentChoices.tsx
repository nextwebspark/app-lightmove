import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { Button, FormError } from "../../../components/ui";
import { formatInstantDate } from "../../../lib/datetime";
import * as privacyPageApi from "../api/privacyPageApi";
import type { PrivacyPage, PrivacyPageAsk, PrivacyPageChoice, PrivacyPageConsent } from "../api/privacyPageApi";
import {
  askContextOf,
  askSilenceOf,
  askTitleOf,
  choiceAfterOf,
  choiceDoneOf,
  choiceLabelOf,
  choiceMeaningOf,
  type ChoiceTerms,
  inForceLineOf,
  manageAnswerLeadOf,
  manageChangedOf,
  manageChangeOf,
} from "../lib/consentPageCopy";
import { Done, refusalOf, RequestClosed } from "./ConsentAnswers";

function day(instant: string | Date | null | undefined): string {
  return formatInstantDate(instant) ?? "";
}

/** `plusMonths` in UTC, as the server dates a yes: the 31st falls back to the month's last day. */
function monthsAfter(from: string | Date, months: number): Date {
  const start = new Date(from);
  const shifted = new Date(
    Date.UTC(start.getUTCFullYear(), start.getUTCMonth() + months, 1, start.getUTCHours(), start.getUTCMinutes()),
  );
  const lastDay = new Date(Date.UTC(shifted.getUTCFullYear(), shifted.getUTCMonth() + 1, 0)).getUTCDate();
  shifted.setUTCDate(Math.min(start.getUTCDate(), lastDay));
  return shifted;
}

function consentOf(page: PrivacyPage, purpose: PrivacyPageConsent["purpose"]): PrivacyPageConsent | undefined {
  return page.consents.find((consent) => consent.purpose === purpose);
}

function rolesOf(page: PrivacyPage): string[] {
  return page.consents.flatMap((consent) =>
    consent.purpose === "mandate" && consent.roleTitle ? [consent.roleTitle] : [],
  );
}

/** A yes to future roles runs from today, or on from the day a consent still running ends. */
function termsOf(page: PrivacyPage): ChoiceTerms {
  const keep = consentOf(page, "keep_on_file");
  const months = keep?.keepOnFileMonths ?? 0;
  const running = keep?.status === "given" ? keep.validUntil : null;
  return {
    firm: page.controllerName ?? "We",
    roles: rolesOf(page),
    months,
    keptUntil: day(monthsAfter(running ?? new Date(), months)),
    agreedOn: day(keep?.answeredAt),
    endsOn: day(keep?.validUntil),
    closesOn: day(page.expiresAt),
  };
}

/** Let it end records nothing, so a reopened reminder reads it from the consent still given and nothing left open. */
function letEndOn(page: PrivacyPage, ask: PrivacyPageAsk): boolean {
  return (
    ask === "renewal" &&
    !page.consents.some((consent) => consent.open) &&
    page.consents.some((consent) => consent.status === "given")
  );
}

/** Equal in size, outline and weight, none filled, so no answer reads as the default (EDPB 03/2022). */
function AnswerButtons({
  ask,
  choices,
  onPick,
}: {
  ask: PrivacyPageAsk;
  choices: PrivacyPageChoice[];
  onPick: (choice: PrivacyPageChoice) => void;
}) {
  return (
    <div className="mt-2 grid gap-2">
      {choices.map((choice) => (
        <button
          key={choice}
          type="button"
          onClick={() => onPick(choice)}
          className="block w-full rounded-u-chip border border-u-border-strong bg-u-surface px-4 py-2.5 text-body font-semibold text-u-text hover:border-u-text3"
        >
          {choiceLabelOf(ask, choice)}
        </button>
      ))}
    </div>
  );
}

function answeredTermOf(choice: PrivacyPageChoice, page: PrivacyPage, terms: ChoiceTerms): string {
  const keep = consentOf(page, "keep_on_file");
  switch (choice) {
    case "all_roles":
      return `Until ${keep?.status === "given" && keep.validUntil ? day(keep.validUntil) : terms.keptUntil}`;
    case "this_role": {
      const position = consentOf(page, "mandate");
      return position?.validUntil
        ? `Until ${day(position.validUntil)}`
        : "While the search is open, and 12 months after";
    }
    case "declined":
      return `Recorded ${day(keep?.answeredAt ?? new Date())}`;
    case "none":
      return `Ends ${terms.endsOn}`;
  }
}

function ChoiceAnswered({ ask, choice, page }: { ask: PrivacyPageAsk; choice: PrivacyPageChoice; page: PrivacyPage }) {
  const terms = termsOf(page);
  const done = choiceDoneOf(ask, choice, terms);
  return (
    <Done title={done.title} body={done.body} isNeutral={choice === "none"}>
      <div className="mt-4 flex items-baseline justify-between gap-3 rounded-u-chip bg-u-raised px-3 py-2.5">
        <span className="min-w-0 text-body font-semibold text-u-text">{choiceLabelOf(ask, choice)}</span>
        <span className="flex-none font-mono text-note text-u-text3">{answeredTermOf(choice, page, terms)}</span>
      </div>
    </Done>
  );
}

/**
 * A request asked in V280's words (`Privacy.dc.html`'s `consent`, `consent-bulk`, `consent-renewal`,
 * `consent-answered`): its answers as equal buttons, none picked unless the email's `?answer=` names one. A pick shows
 * what it means and one Confirm, and only Confirm records — a mail scanner opens every link in an email.
 */
export function ConsentChoiceRequest({
  token,
  page,
  ask,
  onSeeChoices,
}: {
  token: string;
  page: PrivacyPage;
  ask: PrivacyPageAsk;
  onSeeChoices?: () => void;
}) {
  const queryClient = useQueryClient();
  const [searchParams] = useSearchParams();
  const offered = page.choices ?? [];
  const [picked, setPicked] = useState<PrivacyPageChoice | null>(
    () => offered.find((choice) => choice === searchParams.get("answer")) ?? null,
  );
  const [isChanging, setIsChanging] = useState(false);
  const [confirmed, setConfirmed] = useState<PrivacyPageChoice | null>(null);
  const [error, setError] = useState<string | null>(null);
  const sending = useMutation({
    mutationFn: (choice: PrivacyPageChoice) => privacyPageApi.answerChoice(token, choice),
    onSuccess: async (_, choice) => {
      await queryClient.invalidateQueries({ queryKey: privacyPageApi.PRIVACY_PAGE_KEY(token) });
      setConfirmed(choice);
    },
    onError: (failure) => setError(refusalOf(failure, page)),
  });

  const answered = confirmed ?? page.choice ?? (letEndOn(page, ask) ? "none" : null);
  if (answered) {
    return <ChoiceAnswered ask={ask} choice={answered} page={page} />;
  }
  if (!page.consents.some((consent) => consent.open)) {
    return <RequestClosed page={page} />;
  }

  const terms = termsOf(page);
  const handlePick = (choice: PrivacyPageChoice) => {
    setError(null);
    setPicked(choice);
    setIsChanging(false);
  };
  const after = picked ? choiceAfterOf(picked) : null;
  return (
    <>
      {picked ? (
        <>
          <p className="m-0 text-note text-u-text3">{askContextOf(ask, terms)}</p>
          <h1 className="mt-2.5 text-title font-semibold">You chose: {choiceLabelOf(ask, picked)}</h1>
          <p className="mt-2 text-body text-u-text2">{choiceMeaningOf(ask, picked, terms)}</p>
          <FormError message={error} />
          <Button
            size="md"
            className="mt-5 w-full"
            loading={sending.isPending}
            onClick={() => {
              setError(null);
              sending.mutate(picked);
            }}
          >
            Confirm
          </Button>
          {after && <p className="mt-2.5 text-note text-u-text3">{after}</p>}
          {isChanging ? (
            <div role="group" aria-label="Choose something else" className="mt-4 border-t border-u-border pt-3.5">
              <h2 className="type-label text-u-text3">Or choose something else</h2>
              <AnswerButtons ask={ask} choices={offered.filter((choice) => choice !== picked)} onPick={handlePick} />
            </div>
          ) : (
            <button
              type="button"
              aria-expanded={false}
              disabled={sending.isPending}
              onClick={() => setIsChanging(true)}
              className="mt-4 text-note font-medium text-u-accent hover:underline"
            >
              Change my answer
            </button>
          )}
        </>
      ) : (
        <>
          <h1 className="m-0 text-title font-semibold">{askTitleOf(ask, terms)}</h1>
          <div role="group" aria-label="Your answer" className="mt-3">
            <AnswerButtons ask={ask} choices={offered} onPick={handlePick} />
          </div>
        </>
      )}
      <p className="mt-4 text-body text-u-text2">{askSilenceOf(ask, terms)}</p>
      {onSeeChoices && (
        <button
          type="button"
          onClick={onSeeChoices}
          className="mt-3.5 text-note font-medium text-u-accent hover:underline"
        >
          See what we hold and your other choices
        </button>
      )}
    </>
  );
}

/**
 * A manage link, from the confirmation email (`Privacy.dc.html`'s `manage`, `manage-empty`, `confirm-narrow`,
 * `narrowed`, `confirm-withdraw`, `withdrawn`): the answer in force and the answers it may change to, each asked once
 * more, since a no stops all contact.
 */
export function ManageAnswer({ token, page }: { token: string; page: PrivacyPage }) {
  const queryClient = useQueryClient();
  const firm = page.controllerName ?? "We";
  const ask = page.ask ?? "position";
  const roles = rolesOf(page);
  const [confirming, setConfirming] = useState<PrivacyPageChoice | null>(null);
  const [changed, setChanged] = useState<PrivacyPageChoice | null>(null);
  const [error, setError] = useState<string | null>(null);
  const changing = useMutation({
    mutationFn: (choice: PrivacyPageChoice) => privacyPageApi.answerChoice(token, choice),
    onSuccess: async (_, choice) => {
      setConfirming(null);
      setChanged(choice);
      await queryClient.invalidateQueries({ queryKey: privacyPageApi.PRIVACY_PAGE_KEY(token) });
    },
    onError: (failure) => setError(refusalOf(failure, page)),
  });

  if (changed) {
    const done = manageChangedOf(changed, firm);
    return (
      <Done title={done.title} body={done.body}>
        <button
          type="button"
          onClick={() => setChanged(null)}
          className="mt-4 text-note font-medium text-u-accent hover:underline"
        >
          See your answer
        </button>
      </Done>
    );
  }

  if (confirming) {
    const confirmation = manageChangeOf(ask, confirming, firm, roles);
    return (
      <>
        <h1 className="m-0 text-title font-semibold">{confirmation.title}</h1>
        <p className="mt-2 text-body text-u-text2">{confirmation.body}</p>
        <FormError message={error} />
        <div className="mt-5 flex flex-wrap justify-end gap-2">
          <Button variant="secondary" size="md" disabled={changing.isPending} onClick={() => setConfirming(null)}>
            Back
          </Button>
          <Button size="md" loading={changing.isPending} onClick={() => changing.mutate(confirming)}>
            Confirm
          </Button>
        </div>
      </>
    );
  }

  const keep = consentOf(page, "keep_on_file");
  const inForce =
    page.choice === "all_roles"
      ? [inForceLineOf(day(keep?.answeredAt), keep?.validUntil ? day(keep.validUntil) : null, null)]
      : page.consents
          .filter((consent) => consent.purpose === "mandate")
          .map((consent) =>
            inForceLineOf(
              day(consent.answeredAt),
              consent.validUntil ? day(consent.validUntil) : null,
              consent.roleTitle,
            ),
          );
  return (
    <>
      <h1 className="m-0 text-title font-semibold">Your answer</h1>
      <p className="mt-2 text-body text-u-text2">{manageAnswerLeadOf(firm)}</p>
      {page.choice ? (
        <>
          <div className="mt-4 rounded-u-card border border-u-border bg-u-raised px-3.5 py-3">
            <span className="block text-body font-semibold text-u-text">{choiceLabelOf(ask, page.choice)}</span>
            {inForce.map((line) => (
              <span key={line} className="mt-0.5 block font-mono text-meta text-u-text3">
                {line}
              </span>
            ))}
          </div>
          {(page.choices ?? []).length > 0 && (
            <div role="group" aria-label="Change your answer" className="mt-4">
              <h2 className="type-label text-u-text3">Change your answer</h2>
              <AnswerButtons
                ask={ask}
                choices={page.choices ?? []}
                onPick={(choice) => {
                  setError(null);
                  setConfirming(choice);
                }}
              />
            </div>
          )}
        </>
      ) : (
        <p className="mt-4 text-body text-u-text2">Nothing you agreed to is in force.</p>
      )}
    </>
  );
}
