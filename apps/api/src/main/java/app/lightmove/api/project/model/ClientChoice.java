package app.lightmove.api.project.model;

import java.util.UUID;

/** A live client record as a picker outside the SPA offers it: its id and name, nothing about its mandates. */
public record ClientChoice(UUID id, String name) {}
