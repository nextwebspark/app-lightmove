package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.NarrativePart;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/** The evaluation parts the model wrote, each grounded in the material; a part it could not ground is absent. */
public record ReportNarrative(Map<NarrativePart, WrittenPart> parts) {

    public static final ReportNarrative NONE = new ReportNarrative(Map.of());

    public ReportNarrative {
        parts = parts.isEmpty() ? Map.of() : Map.copyOf(new EnumMap<>(parts));
    }

    public Optional<WrittenPart> part(NarrativePart part) {
        return Optional.ofNullable(parts.get(part));
    }
}
