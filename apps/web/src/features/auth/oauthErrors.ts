import { signInWording } from "./wording";
/**
 * Turning an OAuth refusal code into something worth showing a person.
 *
 * Shared by the login and signup screens, which offer the same buttons and so must answer the same
 * refusals the same way. The sentences name no provider: which one refused is the server's business,
 * and naming one would be wrong the moment a second is configured.
 */

/**
 * The sentence to show, or **null when there is nothing to say** — a cancellation is not an error, and reporting one
 * read as a broken button.
 */
export function messageForOAuthError(code: string): string | null {
  switch (code) {
    case "OAUTH_CANCELLED":
      return null;
    case "EMAIL_NOT_WORK_ADDRESS":
      return signInWording.text("oauthErrors.pleaseSignInWithYour");
    case "EMAIL_NOT_VERIFIED":
      return signInWording.text("oauthErrors.yourProviderReportsThatAddress");
    case "ACCOUNT_SUSPENDED":
      return signInWording.text("oauthErrors.thisAccountHasBeenSuspended");
    case "EMAIL_DISPOSABLE":
      return signInWording.text("oauthErrors.pleaseUseYourWorkEmail");
    case "EMAIL_UNDELIVERABLE":
      return signInWording.text("oauthErrors.thatAddressDoesNotAppear");
    default:
      // Not "or use your password": the account may well not have one — someone who has only ever
      // signed in with a provider has no password to fall back to, and the form sits directly above
      // this message anyway for anyone who does. Retrying is also the honest advice, because the
      // likeliest cause is ours: the authorisation request lives in the server's session, and a
      // restart, a 30-minute timeout, or a callback landing on a second instance loses it. A fresh
      // attempt starts a fresh request and works.
      return signInWording.text("oauthErrors.signInDidntCompletePlease");
  }
}
