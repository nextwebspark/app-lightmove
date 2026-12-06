package app.lightmove.api.candidate.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * A colleague records what the person answered (V280). {@code choice} is a {@code ConsentChoice} token;
 * {@code projectIds} the positions it is about, at least one for {@code this_role}. The note, the person's consent
 * evidence files, or both prove it; {@code none} always takes a note saying why. {@code emailCopy} sends the person a
 * confirmation of a yes.
 */
public record RecordConsentChoiceRequest(@NotBlank String choice, @Size(max = 20) List<UUID> projectIds,
                                         @Valid ConsentProofNoteRequest note, @Size(max = 10) List<UUID> documentIds,
                                         Boolean emailCopy) {}
