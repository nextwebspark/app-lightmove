package app.lightmove.api.candidate.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Asks one person (V280): about the position in {@code projectId}, or about future roles when it is null. An older
 * screen names {@code purposes} as {@code ConsentPurpose} wire tokens instead, kept for one release; {@code nameClient}
 * true names the client in the email.
 */
public record ConsentRequestRequest(@Size(max = 3) List<@NotNull String> purposes, UUID projectId,
                                    Boolean nameClient) {}
