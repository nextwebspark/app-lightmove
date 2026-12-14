package app.lightmove.api.candidate.model;

import app.lightmove.api.core.email.model.UnsubscribeLink;

/** A candidate's stop link as minted: the email's stop, and their privacy page under the same token. */
public record MintedStopLink(String privacyPageUrl, UnsubscribeLink stop) {
}
