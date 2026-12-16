package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.EvidenceSourceKind;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * One piece of material an AI draft cited, as stored: what it is, the note, call or document it points at, and when.
 * Its chip's words ("Note · Yara Haddad") are resolved each time it is read, never stored, so no colleague's name
 * outlives a rename or an erasure; the {@code label} an earlier row stored is ignored.
 *
 * @param refId the note's, the meeting's or the document's id; null for the profile, or a call booked outside the app
 * @param at    when the note was written, the call held or the file uploaded; null for the profile
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@NamedInterface(name = "api", propagate = false)
public record EvidenceSource(EvidenceSourceKind kind, UUID refId, Instant at) {}
