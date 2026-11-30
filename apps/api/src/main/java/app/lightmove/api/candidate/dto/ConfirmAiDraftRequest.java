package app.lightmove.api.candidate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Confirm one AI draft as it stands.
 *
 * @param version the version the editor opened — a stale one is refused
 * @param key     the draft's key as the assessment names it: a criterion's {@code key}, or {@code report:<section>}
 */
public record ConfirmAiDraftRequest(
        @NotNull Long version,
        @NotBlank @Size(max = 300) String key
) {}
