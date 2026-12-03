package app.lightmove.api.workspace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The DPA sheet's tick (#1332): the version it showed. */
public record AcceptDpaRequest(@NotBlank @Size(max = 32) String version) {}
