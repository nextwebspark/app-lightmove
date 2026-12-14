package app.lightmove.api.candidate.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A person's consent colour (#1475): {@code tone} is a {@code ConsentStandingTone} token; {@code reviewFrom} the day the
 * retention review lists them from once nothing else holds them, null while a consent for an open position does
 * ({@code heldWhileOpen}). {@code choice} is a {@code ConsentChoiceStanding} token across every position (V280), and
 * {@code thisRolePositionIds} the positions a yes to named roles stands on.
 */
public record ConsentStandingResponse(String tone, Instant reviewFrom, boolean heldWhileOpen, String choice,
                                      List<UUID> thisRolePositionIds) {}
