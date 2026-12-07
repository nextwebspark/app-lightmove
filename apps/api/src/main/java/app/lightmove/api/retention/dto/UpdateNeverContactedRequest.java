package app.lightmove.api.retention.dto;

import jakarta.validation.constraints.NotNull;

/** Whether the daily pass may erase the never-contacted without anyone pressing Delete. */
public record UpdateNeverContactedRequest(@NotNull Boolean autoErase) {}
