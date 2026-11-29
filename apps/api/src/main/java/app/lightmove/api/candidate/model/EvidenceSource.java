package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.EvidenceSourceKind;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.UUID;

/**
 * One piece of material an AI draft cited, resolved when it was drafted: what it is, the note, call or document it
 * points at, and the words and date its chip is drawn from ("Note · Yara Haddad", 16 Sep).
 *
 * @param refId the note's, the meeting's or the document's id; null for the profile, or a call booked outside the app
 * @param at    when the note was written, the call held or the file uploaded; null for the profile
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EvidenceSource(EvidenceSourceKind kind, UUID refId, String label, Instant at) {}
