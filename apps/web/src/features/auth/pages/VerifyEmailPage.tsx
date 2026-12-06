import { useEffect, useRef, useState, type FormEvent } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { Button, Card, Field, Input, Logo } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { messageFor } from "../../../lib/errorCodes";
import { isMfaChallenge } from "../api/types";
import { useAuth } from "../AuthProvider";
import * as authApi from "../api/authApi";
import { SendFailedNotice } from "../components/SendFailedNotice";
import { homeFor } from "../homeFor";
import { TWO_FACTOR_SIGN_IN_PATH } from "./TwoFactorChallengePage";
import { signInWording } from "../wording";

type State = "verifying" | "success" | "failed";

/**
 * Where the emailed verification link lands (the SPA, not raw API JSON). Redeeming signs this browser in, so Continue
 * always leads somewhere.
 */
export function VerifyEmailPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { user, verifyEmail, reload } = useAuth();

  const [state, setState] = useState<State>("verifying");
  const [message, setMessage] = useState("");
  const [continuing, setContinuing] = useState(false);

  /**
   * React 18+ runs effects twice in development StrictMode. The verification token is single-use, so a
   * second call would consume nothing and report "this link is not valid" over a verification that had
   * in fact just succeeded. Guarding on a ref rather than on state, because state updates are async and
   * the second invocation would win the race.
   */
  const attempted = useRef(false);

  useEffect(() => {
    if (attempted.current) {
      return;
    }
    attempted.current = true;

    const token = searchParams.get("token");
    if (!token) {
      setState("failed");
      setMessage(signInWording.text("verifyEmailPage.thisLinkIsMissingIts"));
      return;
    }

    void (async () => {
      try {
        if (isMfaChallenge(await verifyEmail(token))) {
          // Verified, but this person turned two-factor on: the link signs nobody in past the code.
          navigate(TWO_FACTOR_SIGN_IN_PATH, { replace: true });
          return;
        }
        setState("success");
      } catch (error) {
        setState("failed");
        setMessage(
          error instanceof ApiRequestError
            ? messageFor(error)
            : signInWording.text("verifyEmailPage.couldNotVerifyYourEmail"),
        );
      }
    })();
  }, [searchParams, verifyEmail, navigate]);

  // A second click on the same link burns nothing and is the commonest way to reach the failure branch.
  // Someone already verified in this browser has done what the link was for, so say so.
  const verifiedAlready = state === "failed" && !!user?.emailVerified;
  const settled = state === "success" || verifiedAlready;

  /**
   * Re-read before routing: the waiting tab has usually finished the wizard, and routing on the redemption-time snapshot
   * sent someone with a workspace back to the create form (now it would found a second workspace).
   */
  const handleContinue = async () => {
    setContinuing(true);
    // homeFor treats null as "no session" and sends them to sign in, which is the honest answer if the
    // re-read failed.
    navigate(homeFor(await reload()), { replace: true });
  };

  return (
    <div className="flex min-h-dvh flex-col items-center justify-center gap-6 p-4 sm:p-6">
      <Logo />

      <Card className="w-[400px] max-w-[94vw] text-center [animation-delay:60ms]">
        {state === "verifying" && (
          <>
            <h1 className="text-[19px] font-semibold">Verifying your email…</h1>
            <p className="mt-2 font-mono text-xs text-u-text3">{signInWording.text("verifyEmailPage.oneMoment")}</p>
          </>
        )}

        {settled && (
          <>
            <div className="mx-auto mb-4 grid size-11 place-items-center rounded-full bg-u-direct-tint">
              <svg className="size-5 text-u-direct" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden="true">
                <path d="M20 6 9 17l-5-5" />
              </svg>
            </div>

            <h1 className="text-[19px] font-semibold">Email verified</h1>
            <p className="mb-6 mt-2 font-mono text-xs text-u-text3">
              {signInWording.text("verifyEmailPage.yourAccountIsConfirmed")}
            </p>

            <Button className="w-full" onClick={handleContinue} disabled={continuing}>
              {continuing ? "One moment…" : "Continue"}
            </Button>
          </>
        )}

        {state === "failed" && !verifiedAlready && (
          <>
            <div className="mx-auto mb-4 grid size-11 place-items-center rounded-full bg-u-offlimits-tint">
              <svg className="size-5 text-u-offlimits" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden="true">
                <path d="M18 6 6 18M6 6l12 12" />
              </svg>
            </div>

            <h1 className="text-[19px] font-semibold">Verification failed</h1>
            <p className="mb-6 mt-2 font-mono text-xs text-u-text3">{message}</p>

            <SendNewLink knownEmail={user?.email ?? null} />

            <Link to="/login" className="mt-4 inline-block text-note text-u-accent hover:underline">
              Back to sign in
            </Link>
          </>
        )}
      </Card>
    </div>
  );
}

/**
 * An expired or already-used link is the commonest failure, and the way on is another link. Signed in,
 * the address is known; otherwise it is asked for. The server answers alike whether or not it exists.
 */
function SendNewLink({ knownEmail }: { knownEmail: string | null }) {
  const [email, setEmail] = useState("");
  const [sending, setSending] = useState(false);
  const [sentTo, setSentTo] = useState<string | null>(null);
  const [sendFailed, setSendFailed] = useState(false);
  const [fieldError, setFieldError] = useState<string | null>(null);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    // The session restore can finish after this mounted, so the known address is read at submit.
    const address = (knownEmail ?? email).trim();
    if (!EMAIL_SHAPE.test(address)) {
      setFieldError(address
        ? signInWording.text("verifyEmailPage.thatDoesntLookLikeA")
        : signInWording.text("verifyEmailPage.enterTheEmailYouSigned"));
      return;
    }
    setSending(true);
    setFieldError(null);
    setSendFailed(false);
    try {
      await authApi.resendVerification(address);
      setSentTo(address);
    } catch {
      setSendFailed(true);
    } finally {
      setSending(false);
    }
  };

  if (sentTo) {
    return (
      <p role="status" className="rounded-lg bg-u-direct-tint px-3 py-2.5 text-left font-mono text-meta text-u-direct">
        {signInWording.text("verifyEmailPage.ifHasAnAccountWaiting", {
          sentTo: sentTo,
        })}
      </p>
    );
  }

  return (
    <form onSubmit={handleSubmit} noValidate className="text-left">
      {sendFailed && <SendFailedNotice />}
      {knownEmail ? (
        <p className="mb-3 text-center text-note text-u-text2">
          We&rsquo;ll send it to <span className="font-medium text-u-text">{knownEmail}</span>.
        </p>
      ) : (
        <Field label="Your email" error={fieldError ?? undefined}>
          <Input
            type="email"
            autoComplete="email"
            autoFocus
            invalid={!!fieldError}
            value={email}
            onChange={(event) => setEmail(event.target.value)}
          />
        </Field>
      )}
      <Button type="submit" loading={sending} className="w-full">
        Send a new link
      </Button>
    </form>
  );
}

const EMAIL_SHAPE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
