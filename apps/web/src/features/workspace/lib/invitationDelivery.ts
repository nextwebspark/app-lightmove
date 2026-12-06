import { workspaceWording } from "../wording";
/** What to say when invitations were saved but their emails were refused by the mail provider. */
export function undeliveredInvitationsMessage(addresses: readonly string[]): string {
  return addresses.length === 1
    ? workspaceWording.text("invitationDelivery.theInvitationToAddressIsSavedToast", { address: addresses[0] })
    : workspaceWording.text("invitationDelivery.theInvitationToPeopleIsSavedToast", { count: addresses.length });
}
