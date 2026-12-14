package app.lightmove.api.candidate.dto;

import java.time.LocalDate;

/** For the export dialog: the day the person last asked for a copy from their privacy page, if lately, or null. */
public record SubjectAccessPreviewResponse(LocalDate requestedOn) {}
