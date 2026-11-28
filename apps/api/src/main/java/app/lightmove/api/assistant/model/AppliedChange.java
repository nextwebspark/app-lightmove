package app.lightmove.api.assistant.model;

import org.jspecify.annotations.Nullable;

/** What became of one proposed change the person confirmed: made, or refused with the code a screen would show. */
public record AppliedChange(int index, boolean applied, @Nullable String refusedCode) {}
