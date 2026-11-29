package app.lightmove.api.migration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** The file about to arrive in parts: its name, as the console shows it, and its size in bytes. */
public record StartBundleUploadRequest(
        @NotBlank @Size(max = 255) String fileName,
        @Positive long sizeBytes
) {
}
