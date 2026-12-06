import { defineWording } from "../../lib/wording/wording";

/** The Billing screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const billingWording = defineWording(
  "billing",
  { page: "Billing" },
  {
    "billingRefusalSheets.contactCreditsAreUsedUp": {
      kind: "description",
      area: "Billing refusal sheets",
      text: "Contact credits are used up",
    },
    "billingRefusalSheets.ourUncavaTrialHasEnded": {
      kind: "description",
      area: "Billing refusal sheets",
      text: "Our Uncava trial has ended",
    },
    "billingRefusalSheets.moreFairUseFor": {
      kind: "description",
      area: "Billing refusal sheets",
      text: "More fair use for {feature}",
    },
    "buyCreditsDialog.usedAfterThisMonthsCredits": {
      kind: "description",
      area: "Buy credits dialog",
      text: "Used after this month's credits run out, and kept for 12 months.",
    },
    "plansDialog.pricesInAedPerStaff": {
      kind: "dialog",
      area: "Plans dialog",
      text: "Prices in AED per staff seat, before 5% VAT. Client contacts are free. You confirm a change on Stripe's page; a move down starts at the end of the month.",
    },
    "seatChargeConfirm.aboutAtOnceForThe": {
      kind: "description",
      area: "Seat charge confirm",
      text: "About {aed} at once for the rest of this period, to {resetDate}",
    },
    "seatChargeConfirm.thisSeatTakesYourBill": {
      kind: "description",
      area: "Seat charge confirm",
      text: "This seat takes your bill to {seatsAfter} seats · {aed} a month{billedYearly}, and each other invitation accepted adds one more. Removing them later refunds nothing.",
    },
    "billingView.theCardWillBeTried": {
      kind: "description",
      area: "Billing view",
      text: "The card will be tried again. Everything keeps working until then.",
    },
    "billingView.theCardWillBeTriedAgain": {
      kind: "description",
      area: "Billing view",
      text: "The card will be tried again. Everything keeps working until then. An admin can update the card.",
    },
    "billingView.chooseAPlanToGet": {
      kind: "description",
      area: "Billing view",
      text: "Choose a plan to get a month of credits at once. Search and AI keep working until {resetDate}.",
    },
    "billingView.leftUntilTheyResetOn": {
      kind: "description",
      area: "Billing view",
      text: "{number} left until they reset on {resets}.",
    },
    "billingView.chooseAPlanAnyTime": {
      kind: "description",
      area: "Billing view",
      text: "Choose a plan any time to keep finding contacts, searching and using AI after that.",
    },
    "billingView.anAdminCanChooseA": {
      kind: "description",
      area: "Billing view",
      text: "An admin can choose a plan to keep everything working after that.",
    },
    "billingView.uncavaInvoicesThisWorkspaceEach": {
      kind: "description",
      area: "Billing view",
      text: "Uncava invoices this workspace each month. Write to {contactEmail} to change the plan or add credits.",
    },
    "settingsBillingPage.yourPlanAndThisMonths": {
      kind: "description",
      area: "Settings billing page",
      text: "Your plan and this month's contact credits. Search and AI are part of the plan.",
    },
    "settingsBillingPage.yourTeamsPlanAndThis": {
      kind: "description",
      area: "Settings billing page",
      text: "Your team's plan and this month's contact credits. Only an admin can change the plan or add credits.",
    },
    "settingsBillingPage.checkoutCancelledNothingWasChargedToast": {
      kind: "toast",
      area: "Settings billing page",
      text: "Checkout cancelled — nothing was charged",
    },
    "settingsBillingPage.stripeHasNotConfirmedTheToast": {
      kind: "toast",
      area: "Settings billing page",
      text: "Stripe has not confirmed the payment yet. It will show here once it does.",
    },
    "settingsBillingPage.yourPlanIsActiveToast": {
      kind: "toast",
      area: "Settings billing page",
      text: "Your plan is active",
    },
    "settingsBillingPage.creditsAddedToast": { kind: "toast", area: "Settings billing page", text: "Credits added" },
    "settingsBillingPage.paymentReceivedWaitingForStripe": {
      kind: "description",
      area: "Settings billing page",
      text: "Payment received — waiting for Stripe to confirm the plan…",
    },
    "settingsBillingPage.paymentReceivedWaitingForStripeTo": {
      kind: "description",
      area: "Settings billing page",
      text: "Payment received — waiting for Stripe to confirm the credits…",
    },
    "settingsBillingPage.invoicedMonthlyByUncava": {
      kind: "description",
      area: "Settings billing page",
      text: "Invoiced monthly by Uncava",
    },
    "settingsBillingPage.searchAndAiIncluded": {
      kind: "description",
      area: "Settings billing page",
      text: "Search and AI included",
    },
    "settingsBillingPage.contactCreditsForTheTrial": {
      kind: "description",
      area: "Settings billing page",
      text: "{number} contact credits for the trial",
    },
    "settingsBillingPage.contactCreditsAMonth": {
      kind: "description",
      area: "Settings billing page",
      text: "{number} contact credits a month",
    },
    "settingsBillingPage.aMonthBeforeVat": {
      kind: "description",
      area: "Settings billing page",
      text: "a month, before VAT",
    },
    "settingsBillingPage.emailFoundPhoneFound": {
      kind: "description",
      area: "Settings billing page",
      text: "Email found {email} · Phone found {phone}",
    },
    "settingsBillingPage.trialCreditsLapsedWhenThe": {
      kind: "description",
      area: "Settings billing page",
      text: "Trial credits lapsed when the trial ended on {resetDate}",
    },
    "settingsBillingPage.trialCreditsLapseWhenThe": {
      kind: "description",
      area: "Settings billing page",
      text: "Trial credits lapse when the trial ends on {resetDate}",
    },
    "settingsBillingPage.resetsToOnUnusedCredits": {
      kind: "description",
      area: "Settings billing page",
      text: "Resets to {number} on {resetDate} · unused credits don't carry over",
    },
    "settingsBillingPage.theMonthResetsOn": {
      kind: "description",
      area: "Settings billing page",
      text: "The month resets on {resetDate}",
    },
    "settingsBillingPage.includesCreditsFromUncava": {
      kind: "description",
      area: "Settings billing page",
      text: "Includes {number} credits from Uncava",
    },
    "settingsBillingPage.thisMonthsUseCouldNot": {
      kind: "description",
      area: "Settings billing page",
      text: "This month's use could not be loaded.",
    },
    "settingsBillingPage.noContactCreditsUsedYet": {
      kind: "empty-state",
      area: "Settings billing page",
      text: "No contact credits used yet this month.",
    },
    "settingsBillingPage.aCreditIsSpentOnly": {
      kind: "description",
      area: "Settings billing page",
      text: "A credit is spent only when an email or phone is found. A lookup that finds nothing, or a contact already on file, is free.",
    },
    "settingsBillingPage.anAdminHasntChosenA": {
      kind: "description",
      area: "Settings billing page",
      text: "An admin hasn't chosen a plan yet.",
    },
    "settingsBillingPage.pickCoreProOrEnterprise": {
      kind: "description",
      area: "Settings billing page",
      text: "Pick Core, Pro or Enterprise. Every plan includes search and AI; the plan sets how many contact credits your team gets each month.",
    },
    "settingsBillingPage.everyPlanIncludesSearchAnd": {
      kind: "description",
      area: "Settings billing page",
      text: "Every plan includes search and AI; the plan sets how many contact credits your team gets each month. Write to {contactEmail} to choose one.",
    },
    "settingsBillingPage.theLastPaymentFailedUpdate": {
      kind: "description",
      area: "Settings billing page",
      text: "The last payment failed — update the card",
    },
    "settingsBillingPage.addedWhenYouChooseA": {
      kind: "description",
      area: "Settings billing page",
      text: "Added when you choose a plan",
    },
  },
);
