package app.lightmove.api.confidentialreport.model;

import java.util.List;

/** A part the model wrote, and the passages of the material it rests on, each found there word for word. */
public record WrittenPart(String text, List<DraftEvidence> evidence) {

    public WrittenPart {
        evidence = List.copyOf(evidence);
    }
}
