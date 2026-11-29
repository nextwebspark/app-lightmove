package app.lightmove.api.confidentialreport.dto;

import java.util.List;

/**
 * One part: what the template asks in its own words, what fills it ({@code field}, a catalogue key, or {@code custom}
 * with the {@code label} and {@code instruction} the AI writes it to), what an empty value does, and whether it waits
 * for an admin to confirm it ({@code flagged}). {@code within} names the repeats it sits in, outermost first; {@code picture}, whether its
 * paragraph holds a picture a picture field can replace. {@code sensitive}: never
 * written or guessed by the AI.
 */
public record TemplatePartResponse(String id, String asks, String kind, String field, String fieldLabel, String label,
                                   String instruction, String ifEmpty, boolean guidance, boolean sensitive,
                                   List<String> within, boolean picture, boolean flagged, boolean confirmed) {}
