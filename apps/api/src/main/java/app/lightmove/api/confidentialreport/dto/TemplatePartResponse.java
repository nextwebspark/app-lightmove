package app.lightmove.api.confidentialreport.dto;

/**
 * One part: what the template asks in its own words, what fills it ({@code field}, a catalogue key, or {@code custom}
 * with the {@code label} and {@code instruction} the AI writes it to), what an empty value does, and whether it waits
 * for an admin to confirm it ({@code flagged}). {@code repeat} is the repeat it sits in. {@code sensitive}: never
 * written or guessed by the AI.
 */
public record TemplatePartResponse(String id, String asks, String kind, String field, String fieldLabel, String label,
                                   String instruction, String ifEmpty, boolean guidance, boolean sensitive,
                                   String repeat, boolean flagged, boolean confirmed) {}
