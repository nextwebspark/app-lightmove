package app.lightmove.api.candidate.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** A colleague records the person's answer (V280), proved by a note, their consent evidence files, or both. */
public record RecordConsentChoiceRequest(@NotBlank String choice, @Size(max = 20) List<UUID> projectIds,
                                         @Valid ConsentProofNoteRequest note, @Size(max = 10) List<UUID> documentIds,
                                         Boolean emailCopy) {}
