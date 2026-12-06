import { defineWording } from "../../lib/wording/wording";

/** The Sign-in screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const signInWording = defineWording(
  "signIn",
  { page: "Sign-in" },
  {
    "dpaUpdateSheet.onlyAdminsAreAskedYour": {
      kind: "dialog",
      area: "DPA update sheet",
      text: "Only admins are asked. Your colleagues keep working as usual.",
    },
    "dpaUpdateSheet.asAnAdminAcceptIt": {
      kind: "dialog",
      area: "DPA update sheet",
      text: "As an admin, accept it for {firm} to keep using this workspace.",
    },
    "dpaUpdateSheet.iAcceptTheDataProcessing": {
      kind: "dialog",
      area: "DPA update sheet",
      text: "I accept the Data Processing Agreement on behalf of this organization.",
    },
    "oauthErrors.pleaseSignInWithYour": {
      kind: "description",
      area: "OAuth errors",
      text: "Please sign in with your work account. Uncava is for search firms.",
    },
    "oauthErrors.yourProviderReportsThatAddress": {
      kind: "description",
      area: "OAuth errors",
      text: "Your provider reports that address as unverified. Verify it with them, then try again.",
    },
    "oauthErrors.thisAccountHasBeenSuspended": {
      kind: "description",
      area: "OAuth errors",
      text: "This account has been suspended.",
    },
    "oauthErrors.pleaseUseYourWorkEmail": {
      kind: "description",
      area: "OAuth errors",
      text: "Please use your work email address.",
    },
    "oauthErrors.thatAddressDoesNotAppear": {
      kind: "description",
      area: "OAuth errors",
      text: "That address does not appear to exist. Check it with your provider, then try again.",
    },
    "oauthErrors.signInDidntCompletePlease": {
      kind: "description",
      area: "OAuth errors",
      text: "Sign-in didn't complete. Please try again.",
    },
    "acceptInvitePage.thisLinkIsMissingIts": {
      kind: "description",
      area: "Accept invite page",
      text: "This link is missing its token.",
    },
    "acceptInvitePage.askAnAdminToSend": {
      kind: "description",
      area: "Accept invite page",
      text: "Ask an admin to send you another.",
    },
    "acceptInvitePage.itMayHaveAlreadyBeen": {
      kind: "description",
      area: "Accept invite page",
      text: "It may have already been used, or been revoked. Ask an admin to send you another.",
    },
    "acceptInvitePage.continueWithTheAccountFor": {
      kind: "error",
      area: "Accept invite page",
      text: "Continue with the account for {email}, the address this invitation was sent to.",
    },
    "acceptInvitePage.theAddressYourInvitationWas": {
      kind: "help",
      area: "Accept invite page",
      text: "The address your invitation was sent to. It can be accepted until {expiresOn}.",
    },
    "acceptInvitePage.theAddressYourInvitationWasSent": {
      kind: "help",
      area: "Accept invite page",
      text: "The address your invitation was sent to.",
    },
    "acceptInvitePage.useAtLeastCharactersWith": {
      kind: "help",
      area: "Accept invite page",
      text: "Use at least 8 characters, with one number.",
    },
    "acceptInvitePage.confirmFirstOpenTheLink": {
      kind: "description",
      area: "Accept invite page",
      text: "Confirm {email} first — open the link in your inbox, and we’ll bring you back here.",
    },
    "acceptInvitePage.youHaveMoreThanOne": {
      kind: "description",
      area: "Accept invite page",
      text: "You have more than one invitation",
    },
    "acceptInvitePage.youllBeInAsSoon": {
      kind: "description",
      area: "Accept invite page",
      text: "You'll be in as soon as you accept.",
    },
    "acceptInvitePage.thisInvitationIsForBut": {
      kind: "description",
      area: "Accept invite page",
      text: "This invitation is for {email}, but you are signed in as {email2}. Sign out, then sign in as {email} — with Google or LinkedIn, choose that account.",
    },
    "acceptInvitePage.confirmFirstOpenTheLinkWe": {
      kind: "description",
      area: "Accept invite page",
      text: "Confirm {email} first: open the link we emailed when you signed up, then open this invitation again.",
    },
    "loginPage.yourAccountWasDeleted": { kind: "description", area: "Login page", text: "Your account was deleted." },
    "oAuthCallbackPage.youCanCloseThisWindow": {
      kind: "description",
      area: "O auth callback page",
      text: "You can close this window.",
    },
    "oAuthCallbackPage.signingYouIn": { kind: "description", area: "O auth callback page", text: "Signing you in…" },
    "providerTermsPage.createYourAccountWith": {
      kind: "description",
      area: "Provider terms page",
      text: "Create your account with {providerLabel}",
    },
    "resetPasswordPage.resetLinksWorkOnceAnd": {
      kind: "description",
      area: "Reset password page",
      text: "Reset links work once and expire after 30 minutes. Request a fresh one — it only takes a moment.",
    },
    "resetPasswordPage.youllBeSignedInAs": {
      kind: "description",
      area: "Reset password page",
      text: "You’ll be signed in as soon as it’s set.",
    },
    "resetPasswordPage.useAtLeastCharactersWith": {
      kind: "description",
      area: "Reset password page",
      text: "Use at least 8 characters, with one number.",
    },
    "signupPage.yourCompanyDomainNotA": {
      kind: "help",
      area: "Signup page",
      text: "Your company domain — not a personal address.",
    },
    "signupPage.useAtLeastCharactersWith": {
      kind: "help",
      area: "Signup page",
      text: "Use at least 8 characters, with one number.",
    },
    "signupVerifyStepPage.sentToItCanTake": {
      kind: "error",
      area: "Signup verify step page",
      text: "Sent to {email} — it can take a minute. Check spam and promotions.",
    },
    "signupVerifyStepPage.stepOfCheckYourInbox": {
      kind: "description",
      area: "Signup verify step page",
      text: "Step 2 of 3 · check your inbox",
    },
    "signupVerifyStepPage.yourEmailDomainIsHow": {
      kind: "description",
      area: "Signup verify step page",
      text: "Your email domain is how we know which firm you work at — so we confirm it before creating anything in that firm’s name.",
    },
    "signupVerifyStepPage.weHaventSeenTheClick": {
      kind: "description",
      area: "Signup verify step page",
      text: "We haven’t seen the click yet. Open the newest email from Uncava — older links stop working.",
    },
    "ssoSignInPage.enterYourWorkEmailWell": {
      kind: "description",
      area: "SSO sign in page",
      text: "Enter your work email. We'll take you to your organisation's sign-in page.",
    },
    "twoFactorChallengePage.couldNotReachUncavaCheck": {
      kind: "error",
      area: "Two factor challenge page",
      text: "Could not reach Uncava. Check your connection and try again.",
    },
    "twoFactorChallengePage.enterOneOfTheRecovery": {
      kind: "description",
      area: "Two factor challenge page",
      text: "Enter one of the recovery codes you saved. Each works once.",
    },
    "twoFactorChallengePage.enterTheDigitCodeFrom": {
      kind: "description",
      area: "Two factor challenge page",
      text: "Enter the 6-digit code from your authenticator app.",
    },
    "verifyEmailPage.thisLinkIsMissingIts": {
      kind: "description",
      area: "Verify email page",
      text: "This link is missing its verification code.",
    },
    "verifyEmailPage.couldNotVerifyYourEmail": {
      kind: "description",
      area: "Verify email page",
      text: "Could not verify your email. Please try again.",
    },
    "verifyEmailPage.oneMoment": { kind: "description", area: "Verify email page", text: "One moment." },
    "verifyEmailPage.yourAccountIsConfirmed": {
      kind: "description",
      area: "Verify email page",
      text: "Your account is confirmed.",
    },
    "verifyEmailPage.thatDoesntLookLikeA": {
      kind: "description",
      area: "Verify email page",
      text: "That doesn't look like a valid email",
    },
    "verifyEmailPage.enterTheEmailYouSigned": {
      kind: "description",
      area: "Verify email page",
      text: "Enter the email you signed up with",
    },
    "verifyEmailPage.ifHasAnAccountWaiting": {
      kind: "description",
      area: "Verify email page",
      text: "If {sentTo} has an account waiting to be confirmed, a new link is on its way. Check spam and promotions too.",
    },
    "workspaceStepPage.stepOfUpdateYourWorkspace": {
      kind: "description",
      area: "Workspace step page",
      text: "Step 3 of 3 · update your workspace",
    },
    "workspaceStepPage.stepOfThisBecomesYour": {
      kind: "description",
      area: "Workspace step page",
      text: "Step 3 of 3 · this becomes your workspace",
    },
    "workspaceMoveNotice.youNoLongerHaveAccess": {
      kind: "description",
      area: "Workspace move notice",
      text: "You no longer have access to {name}.",
    },
    "workspaceMoveNotice.youNoLongerHaveAccessToThatWorkspace": {
      kind: "description",
      area: "Workspace move notice",
      text: "You no longer have access to that workspace.",
    },
    "workspaceMoveNotice.youreNowIn": {
      kind: "description",
      area: "Workspace move notice",
      text: "You're now in {name}.",
    },
    "workspaceMoveNotice.youNoLongerHaveAccessTo": {
      kind: "description",
      area: "Workspace move notice",
      text: "You no longer have access to {name} — you're now in {name2}.",
    },
  },
);
