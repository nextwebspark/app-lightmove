package app.lightmove.api.workspace.dto;

import jakarta.validation.constraints.Size;

/** Settings → General's Language: a language code, or null for English. */
public record UpdateWorkspaceLanguageRequest(
        @Size(max = 16, message = "Pick a language from the list")
        String language
) {}
