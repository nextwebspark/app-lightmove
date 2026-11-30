package app.lightmove.api.candidate.dto;

import java.time.Instant;

/**
 * A person's consent colour (#1475): {@code tone} is a {@code ConsentStandingTone} token; {@code reviewFrom} the day the
 * retention review lists them from once nothing else holds them, null while a consent for an open position does
 * ({@code heldWhileOpen}).
 */
public record ConsentStandingResponse(String tone, Instant reviewFrom, boolean heldWhileOpen) {}
