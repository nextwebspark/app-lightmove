package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.Gender;
import app.lightmove.api.candidate.constant.LocalNational;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** One spreadsheet row's background cells for an executive it filed; each null where the row states none. */
@NamedInterface(name = "api", propagate = false)
public record ImportedBackground(UUID candidateId, LocalNational localNational, String nationality, Gender gender) {

    public boolean statesNothing() {
        return localNational == null && nationality == null && gender == null;
    }
}
